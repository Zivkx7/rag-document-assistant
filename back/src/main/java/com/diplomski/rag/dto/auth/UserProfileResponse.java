package com.diplomski.rag.dto.auth;

import com.diplomski.rag.domain.User;

import java.time.Instant;

public record UserProfileResponse(
        String username,
        String email,
        String role,
        Instant createdAt
) {
    public static UserProfileResponse from(User user) {
        return new UserProfileResponse(
                user.getUsername(),
                user.getEmail(),
                user.getRole().name(),
                user.getCreatedAt()
        );
    }
}
