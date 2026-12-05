package com.campusfix.dto;

import java.util.Set;

import jakarta.validation.constraints.NotNull;

/** The complete set of categories a staff member specialises in. An empty set clears them. */
public record SpecialtiesRequest(
        @NotNull(message = "categoryIds is required")
        Set<Long> categoryIds) {
}
