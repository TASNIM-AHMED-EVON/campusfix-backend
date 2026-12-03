package com.campusfix.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.campusfix.entity.Role;
import com.campusfix.entity.User;
import com.campusfix.enums.RoleName;
import com.campusfix.repository.RoleRepository;
import com.campusfix.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AdminAccountInitializerTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    private AdminAccountInitializer initializer(String email, String password) {
        return new AdminAccountInitializer(userRepository, roleRepository, passwordEncoder, email, password);
    }

    @Test
    void createsTheAdminWhenConfiguredAndMissing() {
        Role adminRole = Role.builder().id(3L).name(RoleName.ADMIN).build();
        when(userRepository.existsByEmail("admin@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.ADMIN)).thenReturn(Optional.of(adminRole));
        when(passwordEncoder.encode("admin-pass")).thenReturn("HASHED");

        initializer("Admin@Campus.edu", "admin-pass").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("admin@campus.edu");
        assertThat(saved.getValue().getPassword()).isEqualTo("HASHED");
        assertThat(saved.getValue().getRole().getName()).isEqualTo(RoleName.ADMIN);
    }

    @Test
    void doesNothingWhenTheAdminAlreadyExists() {
        when(userRepository.existsByEmail("admin@campus.edu")).thenReturn(true);

        initializer("admin@campus.edu", "admin-pass").run(null);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void doesNothingWhenNoAdminIsConfigured() {
        initializer("", "").run(null);

        verifyNoInteractions(userRepository, roleRepository, passwordEncoder);
    }
}
