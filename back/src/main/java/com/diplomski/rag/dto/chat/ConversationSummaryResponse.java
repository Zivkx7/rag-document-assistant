package com.diplomski.rag.dto.chat;

import com.diplomski.rag.domain.Conversation;

import java.time.Instant;

public record ConversationSummaryResponse(
        Long id,
        String title,
        Instant createdAt,
        Instant updatedAt
) {
    public static ConversationSummaryResponse from(Conversation conversation) {
        return new ConversationSummaryResponse(
                conversation.getId(),
                conversation.getTitle(),
                conversation.getCreatedAt(),
                conversation.getUpdatedAt()
        );
    }
}
