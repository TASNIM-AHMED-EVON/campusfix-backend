package com.campusfix.dto;

import java.time.Instant;

import com.campusfix.entity.User;

/** Safe view of a user: never contains the password hash. */
public record UserResponse(
        Long id,
        String name,
        String email,
        String phone,
        String role,
        boolean active,
        Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole().getName().name(),
                user.isActive(),
                user.getCreatedAt());
    }
}
