package com.campusfix.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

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
import com.campusfix.dto.RequestResponse;
import com.campusfix.enums.PriorityLevel;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.Severity;
import com.campusfix.exception.GlobalExceptionHandler;
import com.campusfix.exception.InvalidRequestException;
import com.campusfix.exception.InvalidStatusTransitionException;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;
import com.campusfix.service.AssignmentService;

@WebMvcTest(AssignmentController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class AssignmentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssignmentService assignmentService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    private RequestResponse response(RequestStatus status) {
        return new RequestResponse(10L, "Wi-Fi down", "Wi-Fi is not working", 1L, "NETWORK",
                "CSE Building", "2", "Lab 2", Severity.HIGH, 45, 24, PriorityLevel.CRITICAL, status,
                1L, "Sam", 7L, "Staff", null, Instant.now(), Instant.now(), null, null);
    }

    // ---------- assign ----------

    @Test
    @WithMockUser(username = "admin@campus.edu", roles = "ADMIN")
    void anAdminCanAssignARequest() throws Exception {
        when(assignmentService.assign(10L, 7L, "admin@campus.edu")).thenReturn(response(RequestStatus.ASSIGNED));

        mockMvc.perform(put("/api/requests/10/assign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":7}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assignedStaffId").value(7));
    }

    @Test
    @WithMockUser(roles = "USER")
    void aNormalUserCannotAssign() throws Exception {
        mockMvc.perform(put("/api/requests/10/assign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":7}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(assignmentService);
    }

    @Test
    @WithMockUser(roles = "MAINTENANCE")
    void maintenanceStaffCannotAssign() throws Exception {
        mockMvc.perform(put("/api/requests/10/assign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":7}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void assigningWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(put("/api/requests/10/assign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":7}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void assigningWithoutAStaffIdIsRejected() throws Exception {
        mockMvc.perform(put("/api/requests/10/assign").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("staffId")));
    }

    @Test
    @WithMockUser(username = "admin@campus.edu", roles = "ADMIN")
    void assigningSomeoneWhoIsNotStaffIsABadRequest() throws Exception {
        when(assignmentService.assign(10L, 1L, "admin@campus.edu"))
                .thenThrow(new InvalidRequestException("User 1 is not an active maintenance staff member"));

        mockMvc.perform(put("/api/requests/10/assign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "admin@campus.edu", roles = "ADMIN")
    void assigningARequestInTheWrongStatusIsAConflict() throws Exception {
        when(assignmentService.assign(10L, 7L, "admin@campus.edu"))
                .thenThrow(new InvalidStatusTransitionException(RequestStatus.IN_PROGRESS, "assign"));

        mockMvc.perform(put("/api/requests/10/assign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":7}"))
                .andExpect(status().isConflict());
    }

    // ---------- reject ----------

    @Test
    @WithMockUser(username = "staff@campus.edu", roles = "MAINTENANCE")
    void staffCanRejectWithAReason() throws Exception {
        when(assignmentService.reject(10L, "staff@campus.edu", "Not my area"))
                .thenReturn(response(RequestStatus.SUBMITTED));

        mockMvc.perform(post("/api/requests/10/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Not my area\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        verify(assignmentService).reject(10L, "staff@campus.edu", "Not my area");
    }

    @Test
    @WithMockUser(roles = "MAINTENANCE")
    void rejectingWithoutAReasonIsRejected() throws Exception {
        mockMvc.perform(post("/api/requests/10/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("reason")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCannotRejectOnBehalfOfStaff() throws Exception {
        mockMvc.perform(post("/api/requests/10/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"No\"}"))
                .andExpect(status().isForbidden());
    }
}
