package com.campusfix.dto;

public record AuthResponse(
        String token,
        String tokenType,
        String name,
        String email,
        String role) {
}
