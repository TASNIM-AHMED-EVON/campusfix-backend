package com.campusfix.controller;

import java.util.Set;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.exception.InvalidRequestException;
import com.campusfix.dto.CategoryResponse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.campusfix.config.SecurityConfig;
import com.campusfix.dto.StaffResponse;
import com.campusfix.dto.UserResponse;
import com.campusfix.exception.DuplicateEmailException;
import com.campusfix.exception.GlobalExceptionHandler;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;
import com.campusfix.service.StaffService;

@WebMvcTest(StaffController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class StaffControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StaffService staffService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    private static final String NEW_STAFF = """
            {"name":"Rafi Hasan","email":"rafi@campus.edu","password":"secret123","phone":"01800000000"}
            """;

    @Test
    void listingStaffWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/staff"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminSeesStaffWithTheirWorkload() throws Exception {
        when(staffService.listActiveStaff(null)).thenReturn(
                List.of(new StaffResponse(7L, "Rafi Hasan", "rafi@campus.edu", "01800000000", 2)));

        mockMvc.perform(get("/api/staff"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Rafi Hasan"))
                .andExpect(jsonPath("$[0].openRequests").value(2));
    }

    @Test
    @WithMockUser(roles = "USER")
    void aNormalUserCannotListStaff() throws Exception {
        mockMvc.perform(get("/api/staff"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(staffService);
    }

    @Test
    @WithMockUser(roles = "MAINTENANCE")
    void maintenanceStaffCannotListColleagues() throws Exception {
        mockMvc.perform(get("/api/staff"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanCreateAStaffAccount() throws Exception {
        when(staffService.createStaff(any())).thenReturn(
                new UserResponse(7L, "Rafi Hasan", "rafi@campus.edu", "01800000000", "MAINTENANCE", true, Instant.now()));

        mockMvc.perform(post("/api/staff").contentType(MediaType.APPLICATION_JSON).content(NEW_STAFF))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MAINTENANCE"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void creatingStaffWithAnInvalidEmailIsRejected() throws Exception {
        mockMvc.perform(post("/api/staff").contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_STAFF.replace("rafi@campus.edu", "not-an-email")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void creatingStaffWithAnExistingEmailIsAConflict() throws Exception {
        when(staffService.createStaff(any())).thenThrow(new DuplicateEmailException("rafi@campus.edu"));

        mockMvc.perform(post("/api/staff").contentType(MediaType.APPLICATION_JSON).content(NEW_STAFF))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "MAINTENANCE")
    void maintenanceStaffCannotCreateAccounts() throws Exception {
        mockMvc.perform(post("/api/staff").contentType(MediaType.APPLICATION_JSON).content(NEW_STAFF))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void theStaffListCanBeFilteredByCategory() throws Exception {
        when(staffService.listActiveStaff(3L)).thenReturn(List.of(new StaffResponse(
                7L, "Rafi Hasan", "rafi@campus.edu", "018", 1,
                List.of(new CategoryResponse(3L, "NETWORK", "Wi-Fi")))));

        mockMvc.perform(get("/api/staff").param("categoryId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].specialties[0].name").value("NETWORK"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanReadAStaffMembersSpecialties() throws Exception {
        when(staffService.getSpecialties(7L)).thenReturn(List.of(new CategoryResponse(3L, "NETWORK", "Wi-Fi")));

        mockMvc.perform(get("/api/staff/7/specialties"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("NETWORK"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanReplaceAStaffMembersSpecialties() throws Exception {
        when(staffService.replaceSpecialties(7L, Set.of(2L, 3L))).thenReturn(new StaffResponse(
                7L, "Rafi Hasan", "rafi@campus.edu", "018", 0,
                List.of(new CategoryResponse(2L, "PLUMBING", "Pipes"), new CategoryResponse(3L, "NETWORK", "Wi-Fi"))));

        mockMvc.perform(put("/api/staff/7/specialties").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryIds\":[2,3]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialties.length()").value(2));

        verify(staffService).replaceSpecialties(7L, Set.of(2L, 3L));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void replacingSpecialtiesWithoutTheListIsRejected() throws Exception {
        mockMvc.perform(put("/api/staff/7/specialties").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anUnknownCategoryIsNotFound() throws Exception {
        when(staffService.replaceSpecialties(7L, Set.of(99L))).thenThrow(new ResourceNotFoundException("Category not found: [99]"));

        mockMvc.perform(put("/api/staff/7/specialties").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryIds\":[99]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void specialtiesOfANonStaffUserAreABadRequest() throws Exception {
        when(staffService.getSpecialties(1L)).thenThrow(new InvalidRequestException("User 1 is not a maintenance staff member"));

        mockMvc.perform(get("/api/staff/1/specialties")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "MAINTENANCE")
    void staffCannotChangeSpecialties() throws Exception {
        mockMvc.perform(put("/api/staff/7/specialties").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryIds\":[3]}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(staffService);
    }
}
