package com.diplomski.rag.dto.chat;

import java.util.List;

public record ConversationDetailResponse(
        Long id,
        String title,
        List<ChatMessageResponse> messages
) {
}
