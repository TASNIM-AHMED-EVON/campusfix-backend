package com.campusfix.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.campusfix.config.SecurityConfig;
import com.campusfix.dto.AnalyticsResponse;
import com.campusfix.dto.AnalyticsResponse.CountItem;
import com.campusfix.dto.AnalyticsResponse.DailyCount;
import com.campusfix.dto.AnalyticsResponse.StaffPerformance;
import com.campusfix.exception.GlobalExceptionHandler;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;
import com.campusfix.service.AnalyticsService;

@WebMvcTest(AnalyticsController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnalyticsService analyticsService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    private AnalyticsResponse sample() {
        return new AnalyticsResponse(10, 4, 6, 1.5, 4.33, 3,
                Map.of("SUBMITTED", 3L, "CLOSED", 6L),
                Map.of("HIGH", 4L),
                List.of(new CountItem("NETWORK", 7)),
                Map.of("5", 2L, "3", 1L),
                List.of(new DailyCount(LocalDate.of(2026, 12, 5), 2)),
                List.of(new StaffPerformance(7L, "Rafi", 5, 1, 4, 4.5, 2)));
    }

    @Test
    void withoutATokenItIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/admin/analytics")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = {"USER", "MAINTENANCE"})
    void onlyAnAdminMaySeeTheAnalytics() throws Exception {
        mockMvc.perform(get("/api/admin/analytics")).andExpect(status().isForbidden());

        verifyNoInteractions(analyticsService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminGetsTheWholeOverview() throws Exception {
        when(analyticsService.build()).thenReturn(sample());

        mockMvc.perform(get("/api/admin/analytics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(10))
                .andExpect(jsonPath("$.openRequests").value(4))
                .andExpect(jsonPath("$.averageResolutionHours").value(1.5))
                .andExpect(jsonPath("$.averageRating").value(4.33))
                .andExpect(jsonPath("$.byStatus.CLOSED").value(6))
                .andExpect(jsonPath("$.byCategory[0].name").value("NETWORK"))
                .andExpect(jsonPath("$.ratingDistribution['5']").value(2))
                .andExpect(jsonPath("$.requestsPerDay[0].date").value("2026-12-05"))
                .andExpect(jsonPath("$.staff[0].averageRating").value(4.5));
    }
}
