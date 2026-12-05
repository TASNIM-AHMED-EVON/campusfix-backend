package com.campusfix.dto;

import com.campusfix.enums.RoleName;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body for an admin creating an account with a chosen role. */
public record CreateUserRequest(
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must be at most 100 characters")
        String name,

        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address")
        @Size(max = 150, message = "email must be at most 150 characters")
        String email,

        // BCrypt only uses the first 72 bytes, so longer passwords are rejected
        @NotBlank(message = "password is required")
        @Size(min = 8, max = 72, message = "password must be between 8 and 72 characters")
        String password,

        @Size(max = 30, message = "phone must be at most 30 characters")
        String phone,

        @NotNull(message = "role is required")
        RoleName role) {
}
