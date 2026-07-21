package com.diplomski.rag.dto.auth;

public record AuthResponse(
        String token,
        String username,
        String role
) {
}
