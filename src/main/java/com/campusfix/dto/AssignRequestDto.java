package com.campusfix.dto;

import jakarta.validation.constraints.NotNull;

public record AssignRequestDto(
        @NotNull(message = "staffId is required")
        Long staffId) {
}
