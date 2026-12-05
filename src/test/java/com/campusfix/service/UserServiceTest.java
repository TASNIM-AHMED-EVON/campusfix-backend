package com.campusfix.service;

import com.campusfix.repository.RoleRepository;
import com.campusfix.exception.ResourceInUseException;
import com.campusfix.exception.InvalidRequestException;
import com.campusfix.exception.DuplicateEmailException;
import com.campusfix.entity.Category;
import com.campusfix.dto.UpdateUserRequest;
import com.campusfix.dto.CreateUserRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.dao.DataIntegrityViolationException;
import org.mockito.ArgumentCaptor;
import java.util.Set;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.campusfix.dto.UserResponse;
import com.campusfix.entity.Role;
import com.campusfix.entity.User;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.UserNotFoundException;
import com.campusfix.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    private User user(long id, String email, RoleName role) {
        return User.builder().id(id).name("User " + id).email(email).password("HASHED")
                .role(Role.builder().id(1L).name(role).build()).build();
    }

    @Test
    void getByEmailReturnsTheMatchingUser() {
        when(userRepository.findByEmail("sam@campus.edu"))
                .thenReturn(Optional.of(user(1, "sam@campus.edu", RoleName.USER)));

        UserResponse response = userService.getByEmail("sam@campus.edu");

        assertThat(response.email()).isEqualTo("sam@campus.edu");
        assertThat(response.role()).isEqualTo("USER");
    }

    @Test
    void getByEmailThrowsWhenTheUserDoesNotExist() {
        when(userRepository.findByEmail("nobody@campus.edu")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getByEmail("nobody@campus.edu"))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessageContaining("nobody@campus.edu");
    }

    @Test
    void getAllMapsEveryUserToAResponseWithoutPasswords() {
        when(userRepository.findAll()).thenReturn(List.of(
                user(1, "sam@campus.edu", RoleName.USER),
                user(2, "admin@campus.edu", RoleName.ADMIN)));

        List<UserResponse> responses = userService.getAll();

        assertThat(responses).extracting(UserResponse::role).containsExactly("USER", "ADMIN");
    }

    private final User admin = user(1, "admin@campus.edu", RoleName.ADMIN);

    @Test
    void getByIdReturnsTheUser() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5, "rafi@campus.edu", RoleName.MAINTENANCE)));

        assertThat(userService.getById(5L).email()).isEqualTo("rafi@campus.edu");
    }

    @Test
    void getByIdThrowsWhenTheUserDoesNotExist() {
        when(userRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getById(9L)).isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void createEncodesThePasswordNormalizesTheEmailAndUsesTheChosenRole() {
        Role adminRole = Role.builder().id(3L).name(RoleName.ADMIN).build();
        when(userRepository.existsByEmail("boss@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.ADMIN)).thenReturn(Optional.of(adminRole));
        when(passwordEncoder.encode("secret123")).thenReturn("HASHED");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse response = userService.create(
                new CreateUserRequest("  Boss ", " Boss@Campus.EDU ", "secret123", null, RoleName.ADMIN));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPassword()).isEqualTo("HASHED");
        assertThat(saved.getValue().getName()).isEqualTo("Boss");
        assertThat(response.email()).isEqualTo("boss@campus.edu");
        assertThat(response.role()).isEqualTo("ADMIN");
    }

    @Test
    void createRejectsAnEmailThatIsAlreadyUsed() {
        when(userRepository.existsByEmail("sam@campus.edu")).thenReturn(true);

        assertThatThrownBy(() -> userService.create(
                new CreateUserRequest("Sam", "sam@campus.edu", "secret123", null, RoleName.USER)))
                .isInstanceOf(DuplicateEmailException.class);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateChangesTheProfileFieldsOfAnotherUser() {
        User target = user(5, "sam@campus.edu", RoleName.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(target));
        when(userRepository.findByEmail("admin@campus.edu")).thenReturn(Optional.of(admin));
        when(userRepository.save(target)).thenReturn(target);

        UserResponse response = userService.update(5L,
                new UpdateUserRequest(" Sam Rahman ", "01700000000", RoleName.USER, false), "admin@campus.edu");

        assertThat(response.name()).isEqualTo("Sam Rahman");
        assertThat(response.phone()).isEqualTo("01700000000");
        assertThat(response.active()).isFalse();
    }

    @Test
    void changingARoleLoadsTheNewRole() {
        User target = user(5, "sam@campus.edu", RoleName.USER);
        Role maintenance = Role.builder().id(2L).name(RoleName.MAINTENANCE).build();
        when(userRepository.findById(5L)).thenReturn(Optional.of(target));
        when(userRepository.findByEmail("admin@campus.edu")).thenReturn(Optional.of(admin));
        when(roleRepository.findByName(RoleName.MAINTENANCE)).thenReturn(Optional.of(maintenance));
        when(userRepository.save(target)).thenReturn(target);

        UserResponse response = userService.update(5L,
                new UpdateUserRequest("Sam", null, RoleName.MAINTENANCE, true), "admin@campus.edu");

        assertThat(response.role()).isEqualTo("MAINTENANCE");
    }

    @Test
    void movingStaffToAnotherRoleClearsTheirSpecialties() {
        User target = user(5, "rafi@campus.edu", RoleName.MAINTENANCE);
        target.getSpecialties().add(Category.builder().id(1L).name("NETWORK").build());
        Role userRole = Role.builder().id(1L).name(RoleName.USER).build();
        when(userRepository.findById(5L)).thenReturn(Optional.of(target));
        when(userRepository.findByEmail("admin@campus.edu")).thenReturn(Optional.of(admin));
        when(roleRepository.findByName(RoleName.USER)).thenReturn(Optional.of(userRole));
        when(userRepository.save(target)).thenReturn(target);

        userService.update(5L, new UpdateUserRequest("Rafi", null, RoleName.USER, true), "admin@campus.edu");

        assertThat(target.getSpecialties()).isEmpty();
    }

    @Test
    void anAdminCannotChangeTheirOwnRole() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.findByEmail("admin@campus.edu")).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> userService.update(1L,
                new UpdateUserRequest("Admin", null, RoleName.USER, true), "admin@campus.edu"))
                .isInstanceOf(InvalidRequestException.class);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void anAdminCannotDeactivateTheirOwnAccount() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.findByEmail("admin@campus.edu")).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> userService.update(1L,
                new UpdateUserRequest("Admin", null, RoleName.ADMIN, false), "admin@campus.edu"))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void anAdminMayStillRenameThemselves() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.findByEmail("admin@campus.edu")).thenReturn(Optional.of(admin));
        when(userRepository.save(admin)).thenReturn(admin);

        UserResponse response = userService.update(1L,
                new UpdateUserRequest("Chief Admin", null, RoleName.ADMIN, true), "admin@campus.edu");

        assertThat(response.name()).isEqualTo("Chief Admin");
    }

    @Test
    void updateThrowsWhenTheUserDoesNotExist() {
        when(userRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.update(9L,
                new UpdateUserRequest("X", null, RoleName.USER, true), "admin@campus.edu"))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void deleteRemovesAnotherUser() {
        User target = user(5, "sam@campus.edu", RoleName.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(target));
        when(userRepository.findByEmail("admin@campus.edu")).thenReturn(Optional.of(admin));

        userService.delete(5L, "admin@campus.edu");

        verify(userRepository).delete(target);
        verify(userRepository).flush();
    }

    @Test
    void anAdminCannotDeleteTheirOwnAccount() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.findByEmail("admin@campus.edu")).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> userService.delete(1L, "admin@campus.edu"))
                .isInstanceOf(InvalidRequestException.class);

        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void aUserWithRequestHistoryCannotBeDeleted() {
        User target = user(5, "sam@campus.edu", RoleName.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(target));
        when(userRepository.findByEmail("admin@campus.edu")).thenReturn(Optional.of(admin));
        doThrow(new DataIntegrityViolationException("fk")).when(userRepository).flush();

        assertThatThrownBy(() -> userService.delete(5L, "admin@campus.edu"))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessageContaining("Deactivate");
    }
}
