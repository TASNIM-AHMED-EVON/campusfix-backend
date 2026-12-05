package com.campusfix.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.campusfix.dto.FeedbackRequest;
import com.campusfix.dto.FeedbackResponse;
import com.campusfix.service.FeedbackService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/requests/{requestId}/feedback")
@RequiredArgsConstructor
public class FeedbackController {

    private final FeedbackService feedbackService;

    /** The requester rates a closed request. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FeedbackResponse submit(@PathVariable Long requestId, @Valid @RequestBody FeedbackRequest request,
            Authentication authentication) {
        return feedbackService.submit(requestId, authentication.getName(), request);
    }

    /** The feedback of a request, or 204 No Content when none was given yet (so the screen can ask without an error). */
    @GetMapping
    public ResponseEntity<FeedbackResponse> get(@PathVariable Long requestId, Authentication authentication) {
        return feedbackService.find(requestId, authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
