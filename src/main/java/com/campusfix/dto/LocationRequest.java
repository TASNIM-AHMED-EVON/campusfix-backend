package com.campusfix.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LocationRequest(
        @NotBlank(message = "building is required")
        @Size(max = 100, message = "building must be at most 100 characters")
        String building,

        @Size(max = 20, message = "floor must be at most 20 characters")
        String floor,

        @Size(max = 50, message = "room must be at most 50 characters")
        String room,

        @Size(max = 255, message = "description must be at most 255 characters")
        String description) {
}
