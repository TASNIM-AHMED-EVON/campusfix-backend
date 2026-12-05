package com.campusfix.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body for creating or updating a category. When "active" is left out, a new category is active and an update keeps the current value. */
public record CategoryRequest(
        @NotBlank(message = "name is required")
        @Size(max = 50, message = "name must be at most 50 characters")
        String name,

        @Size(max = 255, message = "description must be at most 255 characters")
        String description,

        Boolean active) {
}
