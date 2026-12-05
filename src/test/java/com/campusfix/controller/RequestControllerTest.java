package com.campusfix.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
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
import org.springframework.security.access.AccessDeniedException;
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
import com.campusfix.exception.InvalidStatusTransitionException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;
import com.campusfix.service.RequestService;

@WebMvcTest(RequestController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class RequestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RequestService requestService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    private static final String VALID_BODY = """
            {"categoryId":1,"title":"Wi-Fi down","description":"Wi-Fi is not working in the lab",
             "building":"CSE Building","floor":"2","room":"Lab 2","severity":"HIGH","affectedPeople":45}
            """;

    private RequestResponse response(RequestStatus status) {
        return new RequestResponse(10L, "Wi-Fi down", "Wi-Fi is not working in the lab", 1L, "NETWORK",
                "CSE Building", "2", "Lab 2", Severity.HIGH, 45, 24, PriorityLevel.CRITICAL, status,
                1L, "Sam", null, null, null, Instant.now(), Instant.now(), null, null);
    }

    // ---------- create ----------

    @Test
    void creatingARequestWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void creatingARequestReturns201WithItsPriority() throws Exception {
        when(requestService.create(eq("sam@campus.edu"), any())).thenReturn(response(RequestStatus.SUBMITTED));

        mockMvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.priorityLevel").value("CRITICAL"))
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void aMissingTitleIsRejected() throws Exception {
        String body = VALID_BODY.replace("\"title\":\"Wi-Fi down\",", "");

        mockMvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("title")));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void aTooShortDescriptionIsRejected() throws Exception {
        String body = VALID_BODY.replace("Wi-Fi is not working in the lab", "too short");

        mockMvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("description")));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void anUnknownSeverityIsRejected() throws Exception {
        String body = VALID_BODY.replace("HIGH", "EXTREME");

        mockMvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void zeroAffectedPeopleIsRejected() throws Exception {
        String body = VALID_BODY.replace("\"affectedPeople\":45", "\"affectedPeople\":0");

        mockMvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("affectedPeople")));
    }

    // ---------- read ----------

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void listingPassesTheStatusFilterToTheService() throws Exception {
        when(requestService.list("sam@campus.edu", RequestStatus.SUBMITTED))
                .thenReturn(List.of(response(RequestStatus.SUBMITTED)));

        mockMvc.perform(get("/api/requests").param("status", "SUBMITTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Wi-Fi down"));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void aMissingRequestIsNotFound() throws Exception {
        when(requestService.getById(99L, "sam@campus.edu"))
                .thenThrow(new ResourceNotFoundException("Request not found: 99"));

        mockMvc.perform(get("/api/requests/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser(username = "other@campus.edu", roles = "USER")
    void someoneElsesRequestIsForbidden() throws Exception {
        when(requestService.getById(10L, "other@campus.edu"))
                .thenThrow(new AccessDeniedException("You cannot view this request"));

        mockMvc.perform(get("/api/requests/10"))
                .andExpect(status().isForbidden());
    }

    // ---------- lifecycle actions ----------

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void aNormalUserCannotStartWork() throws Exception {
        mockMvc.perform(post("/api/requests/10/start"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(requestService);
    }

    @Test
    @WithMockUser(username = "staff@campus.edu", roles = "MAINTENANCE")
    void maintenanceStaffCanStartWork() throws Exception {
        when(requestService.startWork(10L, "staff@campus.edu")).thenReturn(response(RequestStatus.IN_PROGRESS));

        mockMvc.perform(post("/api/requests/10/start"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    @WithMockUser(username = "staff@campus.edu", roles = "MAINTENANCE")
    void resolvingWithBlankNotesIsRejected() throws Exception {
        mockMvc.perform(post("/api/requests/10/resolve").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("notes")));
    }

    @Test
    @WithMockUser(username = "staff@campus.edu", roles = "MAINTENANCE")
    void resolvingPassesTheNotesToTheService() throws Exception {
        when(requestService.resolve(10L, "staff@campus.edu", "Network switch replaced"))
                .thenReturn(response(RequestStatus.RESOLVED));

        mockMvc.perform(post("/api/requests/10/resolve").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Network switch replaced\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        verify(requestService).resolve(10L, "staff@campus.edu", "Network switch replaced");
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void confirmingAResolvedRequestClosesIt() throws Exception {
        when(requestService.confirmResolution(10L, "sam@campus.edu")).thenReturn(response(RequestStatus.CLOSED));

        mockMvc.perform(post("/api/requests/10/confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void confirmingARequestInTheWrongStatusIsAConflict() throws Exception {
        when(requestService.confirmResolution(10L, "sam@campus.edu"))
                .thenThrow(new InvalidStatusTransitionException(RequestStatus.SUBMITTED, "close"));

        mockMvc.perform(post("/api/requests/10/confirm"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("SUBMITTED")));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void reportingAProblemSendsTheRequestBackToTheAdmin() throws Exception {
        when(requestService.reportProblem(10L, "sam@campus.edu")).thenReturn(response(RequestStatus.SUBMITTED));

        mockMvc.perform(post("/api/requests/10/reopen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    // ---------- update and delete ----------

    @Test
    void editingARequestWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(put("/api/requests/10").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void theRequesterCanEditARequest() throws Exception {
        when(requestService.update(eq(10L), eq("sam@campus.edu"), any())).thenReturn(response(RequestStatus.SUBMITTED));

        mockMvc.perform(put("/api/requests/10").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void editingWithAMissingTitleIsRejected() throws Exception {
        String body = VALID_BODY.replace("\"title\":\"Wi-Fi down\",", "");

        mockMvc.perform(put("/api/requests/10").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(requestService);
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void editingAnAssignedRequestIsAConflict() throws Exception {
        when(requestService.update(eq(10L), eq("sam@campus.edu"), any()))
                .thenThrow(new InvalidStatusTransitionException(RequestStatus.ASSIGNED, "edit"));

        mockMvc.perform(put("/api/requests/10").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(username = "other@campus.edu", roles = "USER")
    void editingSomeoneElsesRequestIsForbidden() throws Exception {
        when(requestService.update(eq(10L), eq("other@campus.edu"), any()))
                .thenThrow(new AccessDeniedException("not yours"));

        mockMvc.perform(put("/api/requests/10").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void deletingARequestWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(delete("/api/requests/10")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void theRequesterCanWithdrawARequest() throws Exception {
        mockMvc.perform(delete("/api/requests/10")).andExpect(status().isNoContent());

        verify(requestService).delete(10L, "sam@campus.edu");
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void deletingARequestInTheWrongStatusIsAConflict() throws Exception {
        org.mockito.Mockito.doThrow(new InvalidStatusTransitionException(RequestStatus.IN_PROGRESS, "delete"))
                .when(requestService).delete(10L, "sam@campus.edu");

        mockMvc.perform(delete("/api/requests/10")).andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(username = "other@campus.edu", roles = "USER")
    void deletingSomeoneElsesRequestIsForbidden() throws Exception {
        org.mockito.Mockito.doThrow(new AccessDeniedException("not yours"))
                .when(requestService).delete(10L, "other@campus.edu");

        mockMvc.perform(delete("/api/requests/10")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@campus.edu", roles = "ADMIN")
    void deletingAnUnknownRequestIsNotFound() throws Exception {
        org.mockito.Mockito.doThrow(new ResourceNotFoundException("Request not found: 99"))
                .when(requestService).delete(99L, "admin@campus.edu");

        mockMvc.perform(delete("/api/requests/99")).andExpect(status().isNotFound());
    }
}
