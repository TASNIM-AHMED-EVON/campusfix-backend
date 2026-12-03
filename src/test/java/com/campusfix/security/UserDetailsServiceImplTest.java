package com.campusfix.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import com.campusfix.entity.Role;
import com.campusfix.entity.User;
import com.campusfix.enums.RoleName;
import com.campusfix.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class UserDetailsServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserDetailsServiceImpl service;

    private User user(RoleName roleName, boolean active) {
        return User.builder()
                .id(1L).name("Sam").email("sam@campus.edu").password("HASHED")
                .role(Role.builder().id(1L).name(roleName).build())
                .active(active)
                .build();
    }

    @Test
    void mapsEmailAndPasswordHash() {
        when(userRepository.findByEmail("sam@campus.edu")).thenReturn(Optional.of(user(RoleName.USER, true)));

        UserDetails details = service.loadUserByUsername("sam@campus.edu");

        assertThat(details.getUsername()).isEqualTo("sam@campus.edu");
        assertThat(details.getPassword()).isEqualTo("HASHED");
    }

    @Test
    void turnsTheRoleIntoARoleAuthority() {
        when(userRepository.findByEmail("sam@campus.edu")).thenReturn(Optional.of(user(RoleName.ADMIN, true)));

        UserDetails details = service.loadUserByUsername("sam@campus.edu");

        assertThat(details.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_ADMIN");
    }

    @Test
    void inactiveUsersAreDisabled() {
        when(userRepository.findByEmail("sam@campus.edu")).thenReturn(Optional.of(user(RoleName.USER, false)));

        assertThat(service.loadUserByUsername("sam@campus.edu").isEnabled()).isFalse();
    }

    @Test
    void lookupIsCaseInsensitiveOnEmail() {
        when(userRepository.findByEmail("sam@campus.edu")).thenReturn(Optional.of(user(RoleName.USER, true)));

        assertThat(service.loadUserByUsername("SAM@Campus.EDU").getUsername()).isEqualTo("sam@campus.edu");
    }

    @Test
    void unknownEmailThrowsUsernameNotFound() {
        when(userRepository.findByEmail("nobody@campus.edu")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("nobody@campus.edu"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
