package com.campusfix.service;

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
}
