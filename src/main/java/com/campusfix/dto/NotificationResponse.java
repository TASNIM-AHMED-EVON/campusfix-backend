package com.campusfix.dto;

import java.time.Instant;

import com.campusfix.entity.Notification;

public record NotificationResponse(
        Long id,
        String title,
        String message,
        Long requestId,
        boolean read,
        Instant createdAt) {

    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getRequest() == null ? null : notification.getRequest().getId(),
                notification.isRead(),
                notification.getCreatedAt());
    }
}
