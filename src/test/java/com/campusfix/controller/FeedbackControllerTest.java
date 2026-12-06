package com.campusfix.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Optional;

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
import com.campusfix.dto.FeedbackResponse;
import com.campusfix.enums.RequestStatus;
import com.campusfix.exception.DuplicateResourceException;
import com.campusfix.exception.GlobalExceptionHandler;
import com.campusfix.exception.InvalidStatusTransitionException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;
import com.campusfix.service.FeedbackService;

@WebMvcTest(FeedbackController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class FeedbackControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FeedbackService feedbackService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    private FeedbackResponse feedback() {
        return new FeedbackResponse(3L, 10L, 5, "Quick and tidy", Instant.parse("2026-12-05T10:00:00Z"));
    }

    @Test
    void ratingWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/requests/10/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void theRequesterCanRateARequest() throws Exception {
        when(feedbackService.submit(eq(10L), eq("sam@campus.edu"), any())).thenReturn(feedback());

        mockMvc.perform(post("/api/requests/10/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"comment\":\"Quick and tidy\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.requestId").value(10));
    }

    @Test
    @WithMockUser(roles = "USER")
    void aRatingOutsideOneToFiveOrMissingIsRejected() throws Exception {
        for (String json : new String[] {"{\"rating\":0}", "{\"rating\":6}", "{\"comment\":\"no stars\"}", "{}"}) {
            mockMvc.perform(post("/api/requests/10/feedback").contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest());
        }

        verifyNoInteractions(feedbackService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void aTooLongCommentIsRejected() throws Exception {
        String json = "{\"rating\":4,\"comment\":\"" + "x".repeat(501) + "\"}";

        mockMvc.perform(post("/api/requests/10/feedback").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "USER")
    void ratingARequestThatIsNotClosedIsAConflict() throws Exception {
        when(feedbackService.submit(eq(10L), any(), any()))
                .thenThrow(new InvalidStatusTransitionException(RequestStatus.RESOLVED, "rate"));

        mockMvc.perform(post("/api/requests/10/feedback").contentType(MediaType.APPLICATION_JSON).content("{\"rating\":5}"))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "USER")
    void ratingTwiceIsAConflict() throws Exception {
        when(feedbackService.submit(eq(10L), any(), any())).thenThrow(new DuplicateResourceException("already"));

        mockMvc.perform(post("/api/requests/10/feedback").contentType(MediaType.APPLICATION_JSON).content("{\"rating\":5}"))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "USER")
    void ratingSomeoneElsesRequestIsForbidden() throws Exception {
        when(feedbackService.submit(eq(10L), any(), any())).thenThrow(new AccessDeniedException("not yours"));

        mockMvc.perform(post("/api/requests/10/feedback").contentType(MediaType.APPLICATION_JSON).content("{\"rating\":5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "USER")
    void ratingAnUnknownRequestIsNotFound() throws Exception {
        when(feedbackService.submit(eq(99L), any(), any())).thenThrow(new ResourceNotFoundException("Request not found: 99"));

        mockMvc.perform(post("/api/requests/99/feedback").contentType(MediaType.APPLICATION_JSON).content("{\"rating\":5}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void theFeedbackOfARequestCanBeRead() throws Exception {
        when(feedbackService.find(10L, "sam@campus.edu")).thenReturn(Optional.of(feedback()));

        mockMvc.perform(get("/api/requests/10/feedback"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comment").value("Quick and tidy"));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu", roles = "USER")
    void noFeedbackYetAnswersNoContent() throws Exception {
        when(feedbackService.find(10L, "sam@campus.edu")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/requests/10/feedback"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    @WithMockUser(roles = "USER")
    void readingFeedbackOfSomeoneElsesRequestIsForbidden() throws Exception {
        when(feedbackService.find(eq(10L), any())).thenThrow(new AccessDeniedException("You cannot view this request"));

        mockMvc.perform(get("/api/requests/10/feedback")).andExpect(status().isForbidden());
    }

    @Test
    void readingFeedbackWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/requests/10/feedback")).andExpect(status().isUnauthorized());
    }
}
