package com.campusfix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.campusfix.dto.AuthResponse;
import com.campusfix.dto.LoginRequest;
import com.campusfix.dto.RegisterRequest;
import com.campusfix.dto.UserResponse;
import com.campusfix.entity.Role;
import com.campusfix.entity.User;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.DuplicateEmailException;
import com.campusfix.repository.RoleRepository;
import com.campusfix.repository.UserRepository;
import com.campusfix.security.JwtService;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthService authService;

    private final Role userRole = Role.builder().id(1L).name(RoleName.USER).build();

    private RegisterRequest registerRequest(String email) {
        return new RegisterRequest("Sam Rahman", email, "secret123", "01700000000");
    }

    @Test
    void registerStoresAnEncodedPasswordNeverThePlainOne() {
        when(userRepository.existsByEmail("sam@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.USER)).thenReturn(Optional.of(userRole));
        when(passwordEncoder.encode("secret123")).thenReturn("HASHED");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.register(registerRequest("sam@campus.edu"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPassword()).isEqualTo("HASHED");
    }

    @Test
    void registerAlwaysAssignsTheUserRole() {
        when(userRepository.existsByEmail("sam@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.USER)).thenReturn(Optional.of(userRole));
        when(passwordEncoder.encode("secret123")).thenReturn("HASHED");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = authService.register(registerRequest("sam@campus.edu"));

        assertThat(response.role()).isEqualTo("USER");
        assertThat(response.email()).isEqualTo("sam@campus.edu");
    }

    @Test
    void registerNormalizesTheEmailToLowerCase() {
        when(userRepository.existsByEmail("sam@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.USER)).thenReturn(Optional.of(userRole));
        when(passwordEncoder.encode("secret123")).thenReturn("HASHED");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.register(registerRequest("  Sam@Campus.EDU "));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("sam@campus.edu");
    }

    @Test
    void registerRejectsAnEmailThatIsAlreadyUsed() {
        when(userRepository.existsByEmail("sam@campus.edu")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequest("sam@campus.edu")))
                .isInstanceOf(DuplicateEmailException.class)
                .hasMessageContaining("sam@campus.edu");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void registerFailsClearlyWhenTheUserRoleIsMissingFromTheDatabase() {
        when(userRepository.existsByEmail("sam@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.USER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.register(registerRequest("sam@campus.edu")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void loginReturnsATokenWithTheUsersRole() {
        User user = User.builder().id(5L).name("Sam Rahman").email("sam@campus.edu")
                .password("HASHED").role(userRole).build();
        when(userRepository.findByEmail("sam@campus.edu")).thenReturn(Optional.of(user));
        when(jwtService.generateToken("sam@campus.edu", "USER")).thenReturn("jwt-token");

        AuthResponse response = authService.login(new LoginRequest("Sam@Campus.edu", "secret123"));

        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
        assertThat(response.token()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.role()).isEqualTo("USER");
    }

    @Test
    void loginDoesNotIssueATokenWhenCredentialsAreWrong() {
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("sam@campus.edu", "wrong")))
                .isInstanceOf(BadCredentialsException.class);

        verify(jwtService, never()).generateToken(any(), any());
    }
}
