package com.diplomski.rag.dto.auth;

import com.diplomski.rag.domain.User;

import java.time.Instant;

public record UserSummaryResponse(
        Long id,
        String username,
        String email,
        String role,
        Instant createdAt
) {
    public static UserSummaryResponse from(User user) {
        return new UserSummaryResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getRole().name(),
                user.getCreatedAt()
        );
    }
}
