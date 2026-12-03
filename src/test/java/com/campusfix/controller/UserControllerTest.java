package com.campusfix.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.campusfix.config.SecurityConfig;
import com.campusfix.dto.UserResponse;
import com.campusfix.exception.GlobalExceptionHandler;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;
import com.campusfix.service.UserService;

@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    private UserResponse sam() {
        return new UserResponse(1L, "Sam Rahman", "sam@campus.edu", null, "USER", true, Instant.now());
    }

    @Test
    void meWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void meReturnsTheLoggedInUsersProfile() throws Exception {
        when(userService.getByEmail("sam@campus.edu")).thenReturn(sam());

        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("sam@campus.edu"));
    }

    @Test
    void validBearerTokenAuthenticatesTheRequest() throws Exception {
        UserDetails details = User.withUsername("sam@campus.edu").password("HASHED").authorities("ROLE_USER").build();
        when(jwtService.isTokenValid("good-token")).thenReturn(true);
        when(jwtService.extractEmail("good-token")).thenReturn("sam@campus.edu");
        when(userDetailsService.loadUserByUsername("sam@campus.edu")).thenReturn(details);
        when(userService.getByEmail("sam@campus.edu")).thenReturn(sam());

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer good-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Sam Rahman"));
    }

    @Test
    void invalidBearerTokenIsUnauthorized() throws Exception {
        when(jwtService.isTokenValid("bad-token")).thenReturn(false);

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer bad-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listingUsersWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void aNormalUserCannotListAllUsers() throws Exception {
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "MAINTENANCE")
    void maintenanceStaffCannotListAllUsers() throws Exception {
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanListAllUsers() throws Exception {
        when(userService.getAll()).thenReturn(List.of(sam()));

        mockMvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("sam@campus.edu"))
                .andExpect(jsonPath("$[0].password").doesNotExist());
    }
}
