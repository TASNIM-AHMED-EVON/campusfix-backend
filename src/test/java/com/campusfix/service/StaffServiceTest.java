package com.campusfix.service;

import com.campusfix.repository.CategoryRepository;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.exception.InvalidRequestException;
import com.campusfix.entity.Category;
import com.campusfix.dto.CategoryResponse;
import java.util.Set;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.campusfix.dto.RegisterRequest;
import com.campusfix.dto.StaffResponse;
import com.campusfix.dto.UserResponse;
import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.DuplicateEmailException;
import com.campusfix.repository.RoleRepository;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StaffServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private ServiceRequestRepository requestRepository;
    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private StaffService service;

    private final Role maintenanceRole = Role.builder().id(2L).name(RoleName.MAINTENANCE).build();

    private RegisterRequest newStaff(String email) {
        return new RegisterRequest("Rafi Hasan", email, "secret123", "01800000000");
    }

    private void stubSuccessfulCreation() {
        when(userRepository.existsByEmail("rafi@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.MAINTENANCE)).thenReturn(Optional.of(maintenanceRole));
        when(passwordEncoder.encode("secret123")).thenReturn("HASHED");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createStaffEncodesThePasswordAndAssignsTheMaintenanceRole() {
        stubSuccessfulCreation();

        UserResponse response = service.createStaff(newStaff("rafi@campus.edu"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPassword()).isEqualTo("HASHED");
        assertThat(response.role()).isEqualTo("MAINTENANCE");
    }

    @Test
    void createStaffNormalizesTheEmail() {
        stubSuccessfulCreation();

        UserResponse response = service.createStaff(newStaff("  Rafi@Campus.EDU "));

        assertThat(response.email()).isEqualTo("rafi@campus.edu");
    }

    @Test
    void createStaffRejectsAnEmailThatIsAlreadyUsed() {
        when(userRepository.existsByEmail("rafi@campus.edu")).thenReturn(true);

        assertThatThrownBy(() -> service.createStaff(newStaff("rafi@campus.edu")))
                .isInstanceOf(DuplicateEmailException.class);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createStaffFailsClearlyWhenTheMaintenanceRoleIsMissing() {
        when(userRepository.existsByEmail("rafi@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.MAINTENANCE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createStaff(newStaff("rafi@campus.edu")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void listShowsHowManyOpenRequestsEachStaffMemberHas() {
        User busy = User.builder().id(7L).name("Busy").email("busy@campus.edu").password("H").role(maintenanceRole).build();
        User free = User.builder().id(8L).name("Free").email("free@campus.edu").password("H").role(maintenanceRole).build();
        when(userRepository.findByRoleNameAndActiveTrue(RoleName.MAINTENANCE)).thenReturn(List.of(busy, free));
        when(requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(
                ServiceRequest.builder().status(RequestStatus.ASSIGNED).build(),
                ServiceRequest.builder().status(RequestStatus.IN_PROGRESS).build(),
                ServiceRequest.builder().status(RequestStatus.CLOSED).build()));
        when(requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(8L)).thenReturn(List.of());

        List<StaffResponse> result = service.listActiveStaff(null);

        assertThat(result).extracting(StaffResponse::openRequests).containsExactly(2L, 0L);
        assertThat(result).extracting(StaffResponse::name).containsExactly("Busy", "Free");
    }

    private final Category network = Category.builder().id(3L).name("NETWORK").build();
    private final Category plumbing = Category.builder().id(2L).name("PLUMBING").build();

    private User staffMember(long id, String name) {
        return User.builder().id(id).name(name).email(name.toLowerCase() + "@campus.edu").password("H")
                .role(maintenanceRole).build();
    }

    @Test
    void listCanBeFilteredToTheSpecialistsOfOneCategory() {
        User networkExpert = staffMember(7L, "Net");
        networkExpert.getSpecialties().add(network);
        User plumber = staffMember(8L, "Plumb");
        plumber.getSpecialties().add(plumbing);
        when(userRepository.findByRoleNameAndActiveTrue(RoleName.MAINTENANCE)).thenReturn(List.of(networkExpert, plumber));
        when(requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());

        List<StaffResponse> result = service.listActiveStaff(3L);

        assertThat(result).extracting(StaffResponse::name).containsExactly("Net");
        assertThat(result.get(0).specialties()).extracting(CategoryResponse::name).containsExactly("NETWORK");
    }

    @Test
    void listShowsEachStaffMembersSpecialtiesInAlphabeticalOrder() {
        User both = staffMember(7L, "Both");
        both.getSpecialties().add(plumbing);
        both.getSpecialties().add(network);
        when(userRepository.findByRoleNameAndActiveTrue(RoleName.MAINTENANCE)).thenReturn(List.of(both));
        when(requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());

        List<StaffResponse> result = service.listActiveStaff(null);

        assertThat(result.get(0).specialties()).extracting(CategoryResponse::name).containsExactly("NETWORK", "PLUMBING");
    }

    @Test
    void getSpecialtiesReturnsTheCategoriesOfTheStaffMember() {
        User staff = staffMember(7L, "Net");
        staff.getSpecialties().add(network);
        when(userRepository.findById(7L)).thenReturn(Optional.of(staff));

        assertThat(service.getSpecialties(7L)).extracting(CategoryResponse::name).containsExactly("NETWORK");
    }

    @Test
    void replaceSpecialtiesSwapsTheWholeSet() {
        User staff = staffMember(7L, "Net");
        staff.getSpecialties().add(plumbing);
        when(userRepository.findById(7L)).thenReturn(Optional.of(staff));
        when(categoryRepository.findAllById(Set.of(3L))).thenReturn(List.of(network));
        when(userRepository.save(staff)).thenReturn(staff);
        when(requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());

        StaffResponse response = service.replaceSpecialties(7L, Set.of(3L));

        assertThat(staff.getSpecialties()).containsExactly(network);
        assertThat(response.specialties()).extracting(CategoryResponse::name).containsExactly("NETWORK");
    }

    @Test
    void replaceSpecialtiesWithAnEmptySetClearsThem() {
        User staff = staffMember(7L, "Net");
        staff.getSpecialties().add(network);
        when(userRepository.findById(7L)).thenReturn(Optional.of(staff));
        when(categoryRepository.findAllById(Set.of())).thenReturn(List.of());
        when(userRepository.save(staff)).thenReturn(staff);
        when(requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());

        service.replaceSpecialties(7L, Set.of());

        assertThat(staff.getSpecialties()).isEmpty();
    }

    @Test
    void replaceSpecialtiesRejectsAnUnknownCategory() {
        User staff = staffMember(7L, "Net");
        when(userRepository.findById(7L)).thenReturn(Optional.of(staff));
        when(categoryRepository.findAllById(Set.of(3L, 99L))).thenReturn(List.of(network));

        assertThatThrownBy(() -> service.replaceSpecialties(7L, Set.of(3L, 99L)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void specialtiesCanOnlyBeSetOnMaintenanceStaff() {
        User plainUser = User.builder().id(1L).name("Sam").email("sam@campus.edu").password("H")
                .role(Role.builder().id(1L).name(RoleName.USER).build()).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(plainUser));

        assertThatThrownBy(() -> service.replaceSpecialties(1L, Set.of(3L)))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void specialtiesOfAnUnknownStaffMemberAreNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getSpecialties(99L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
