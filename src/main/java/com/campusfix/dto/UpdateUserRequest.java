package com.campusfix.dto;

import com.campusfix.enums.RoleName;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body for an admin editing an account. The email and password are not changed here. */
public record UpdateUserRequest(
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must be at most 100 characters")
        String name,

        @Size(max = 30, message = "phone must be at most 30 characters")
        String phone,

        @NotNull(message = "role is required")
        RoleName role,

        @NotNull(message = "active is required")
        Boolean active) {
}
