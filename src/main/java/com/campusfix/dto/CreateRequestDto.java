package com.campusfix.dto;

import com.campusfix.enums.Severity;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateRequestDto(
        @NotNull(message = "categoryId is required")
        Long categoryId,

        @NotBlank(message = "title is required")
        @Size(max = 150, message = "title must be at most 150 characters")
        String title,

        @NotBlank(message = "description is required")
        @Size(min = 10, max = 2000, message = "description must be between 10 and 2000 characters")
        String description,

        @NotBlank(message = "building is required")
        @Size(max = 100, message = "building must be at most 100 characters")
        String building,

        @Size(max = 20, message = "floor must be at most 20 characters")
        String floor,

        @Size(max = 50, message = "room must be at most 50 characters")
        String room,

        @NotNull(message = "severity is required")
        Severity severity,

        @NotNull(message = "affectedPeople is required")
        @Min(value = 1, message = "affectedPeople must be at least 1")
        @Max(value = 100000, message = "affectedPeople is too large")
        Integer affectedPeople) {
}
