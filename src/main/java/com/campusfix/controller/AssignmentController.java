package com.campusfix.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campusfix.dto.AssignRequestDto;
import com.campusfix.dto.RejectRequestDto;
import com.campusfix.dto.RequestResponse;
import com.campusfix.service.AssignmentService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/requests/{id}")
@RequiredArgsConstructor
public class AssignmentController {

    private final AssignmentService assignmentService;

    @PutMapping("/assign")
    @PreAuthorize("hasRole('ADMIN')")
    public RequestResponse assign(@PathVariable Long id, @Valid @RequestBody AssignRequestDto dto,
            Authentication authentication) {
        return assignmentService.assign(id, dto.staffId(), authentication.getName());
    }

    @PostMapping("/reject")
    @PreAuthorize("hasRole('MAINTENANCE')")
    public RequestResponse reject(@PathVariable Long id, @Valid @RequestBody RejectRequestDto dto,
            Authentication authentication) {
        return assignmentService.reject(id, authentication.getName(), dto.reason());
    }
}
