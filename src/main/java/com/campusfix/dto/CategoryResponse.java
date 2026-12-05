package com.campusfix.dto;

import com.campusfix.entity.Category;

public record CategoryResponse(Long id, String name, String description, boolean active) {

    /** Convenience for places that only deal with active categories. */
    public CategoryResponse(Long id, String name, String description) {
        this(id, name, description, true);
    }

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getDescription(), category.isActive());
    }
}
