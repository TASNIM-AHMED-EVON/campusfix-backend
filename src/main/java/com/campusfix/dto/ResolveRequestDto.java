package com.campusfix.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResolveRequestDto(
        @NotBlank(message = "notes are required")
        @Size(max = 2000, message = "notes must be at most 2000 characters")
        String notes) {
}
