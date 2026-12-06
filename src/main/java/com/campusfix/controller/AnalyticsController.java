package com.campusfix.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campusfix.dto.AnalyticsResponse;
import com.campusfix.service.AnalyticsService;

import lombok.RequiredArgsConstructor;

/** Overview numbers for administrators. */
@RestController
@RequestMapping("/api/admin/analytics")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping
    public AnalyticsResponse analytics() {
        return analyticsService.build();
    }
}
