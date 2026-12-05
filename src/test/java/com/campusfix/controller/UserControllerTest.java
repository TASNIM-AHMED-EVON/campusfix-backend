package com.campusfix.controller;

import com.campusfix.exception.UserNotFoundException;
import com.campusfix.exception.ResourceInUseException;
import com.campusfix.exception.InvalidRequestException;
import com.campusfix.exception.DuplicateEmailException;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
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

    private static final String NEW_USER = """
            {"name":"Rafi Hasan","email":"rafi@campus.edu","password":"secret123","phone":"018","role":"MAINTENANCE"}
            """;
    private static final String EDIT_USER = """
            {"name":"Rafi Hasan","phone":"018","role":"MAINTENANCE","active":true}
            """;

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanReadOneUser() throws Exception {
        when(userService.getById(1L)).thenReturn(sam());

        mockMvc.perform(get("/api/users/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("sam@campus.edu"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void readingAnUnknownUserIsNotFound() throws Exception {
        when(userService.getById(9L)).thenThrow(new UserNotFoundException("9"));

        mockMvc.perform(get("/api/users/9")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "USER")
    void aNormalUserCannotReadAnotherUserById() throws Exception {
        mockMvc.perform(get("/api/users/1")).andExpect(status().isForbidden());

        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanCreateAUserWithARole() throws Exception {
        when(userService.create(any())).thenReturn(
                new UserResponse(7L, "Rafi Hasan", "rafi@campus.edu", "018", "MAINTENANCE", true, Instant.now()));

        mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(NEW_USER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MAINTENANCE"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void creatingAUserWithoutARoleIsRejected() throws Exception {
        mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_USER.replace(",\"role\":\"MAINTENANCE\"", "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void creatingAUserWithAnExistingEmailIsAConflict() throws Exception {
        when(userService.create(any())).thenThrow(new DuplicateEmailException("rafi@campus.edu"));

        mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(NEW_USER))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "MAINTENANCE")
    void staffCannotCreateUpdateOrDeleteUsers() throws Exception {
        mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(NEW_USER))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/users/7").contentType(MediaType.APPLICATION_JSON).content(EDIT_USER))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/users/7")).andExpect(status().isForbidden());

        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(username = "admin@campus.edu", roles = "ADMIN")
    void anAdminCanUpdateAUser() throws Exception {
        when(userService.update(eq(7L), any(), eq("admin@campus.edu"))).thenReturn(
                new UserResponse(7L, "Rafi Hasan", "rafi@campus.edu", "018", "MAINTENANCE", true, Instant.now()));

        mockMvc.perform(put("/api/users/7").contentType(MediaType.APPLICATION_JSON).content(EDIT_USER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Rafi Hasan"));
    }

    @Test
    @WithMockUser(username = "admin@campus.edu", roles = "ADMIN")
    void updatingYourOwnRoleIsABadRequest() throws Exception {
        when(userService.update(eq(1L), any(), eq("admin@campus.edu")))
                .thenThrow(new InvalidRequestException("You cannot change your own role or deactivate your own account"));

        mockMvc.perform(put("/api/users/1").contentType(MediaType.APPLICATION_JSON).content(EDIT_USER))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "admin@campus.edu", roles = "ADMIN")
    void anAdminCanDeleteAUser() throws Exception {
        mockMvc.perform(delete("/api/users/7")).andExpect(status().isNoContent());

        verify(userService).delete(7L, "admin@campus.edu");
    }

    @Test
    @WithMockUser(username = "admin@campus.edu", roles = "ADMIN")
    void deletingAUserWithHistoryIsAConflict() throws Exception {
        doThrow(new ResourceInUseException("has history")).when(userService).delete(7L, "admin@campus.edu");

        mockMvc.perform(delete("/api/users/7")).andExpect(status().isConflict());
    }
}
