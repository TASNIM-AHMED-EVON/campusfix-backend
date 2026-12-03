package com.campusfix.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.campusfix.config.SecurityConfig;
import com.campusfix.dto.NotificationResponse;
import com.campusfix.exception.GlobalExceptionHandler;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;
import com.campusfix.service.NotificationService;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    private NotificationResponse notification(boolean read) {
        return new NotificationResponse(5L, "Request resolved", "Request #10 has been RESOLVED.", 10L, read, Instant.now());
    }

    @Test
    void listingWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "sam@campus.edu")
    void listReturnsTheUsersNotifications() throws Exception {
        when(notificationService.list("sam@campus.edu", false)).thenReturn(List.of(notification(false)));

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Request resolved"))
                .andExpect(jsonPath("$[0].read").value(false));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu")
    void listCanBeLimitedToUnreadNotifications() throws Exception {
        when(notificationService.list("sam@campus.edu", true)).thenReturn(List.of());

        mockMvc.perform(get("/api/notifications").param("unreadOnly", "true"))
                .andExpect(status().isOk());

        verify(notificationService).list("sam@campus.edu", true);
    }

    @Test
    @WithMockUser(username = "sam@campus.edu")
    void unreadCountIsReturned() throws Exception {
        when(notificationService.unreadCount("sam@campus.edu")).thenReturn(3L);

        mockMvc.perform(get("/api/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3));
    }

    @Test
    @WithMockUser(username = "sam@campus.edu")
    void markingANotificationAsReadReturnsIt() throws Exception {
        when(notificationService.markAsRead(5L, "sam@campus.edu")).thenReturn(notification(true));

        mockMvc.perform(put("/api/notifications/5/read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));
    }

    @Test
    @WithMockUser(username = "other@campus.edu")
    void markingSomeoneElsesNotificationIsForbidden() throws Exception {
        when(notificationService.markAsRead(5L, "other@campus.edu"))
                .thenThrow(new AccessDeniedException("This notification belongs to another user"));

        mockMvc.perform(put("/api/notifications/5/read"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "sam@campus.edu")
    void markingAMissingNotificationIsNotFound() throws Exception {
        when(notificationService.markAsRead(99L, "sam@campus.edu"))
                .thenThrow(new ResourceNotFoundException("Notification not found: 99"));

        mockMvc.perform(put("/api/notifications/99/read"))
                .andExpect(status().isNotFound());
    }
}
