package com.campusfix.dto;

import java.time.Instant;

import com.campusfix.entity.Feedback;

public record FeedbackResponse(Long id, Long requestId, int rating, String comment, Instant createdAt) {

    public static FeedbackResponse from(Feedback feedback) {
        return new FeedbackResponse(feedback.getId(), feedback.getRequest().getId(), feedback.getRating(),
                feedback.getComment(), feedback.getCreatedAt());
    }
}
