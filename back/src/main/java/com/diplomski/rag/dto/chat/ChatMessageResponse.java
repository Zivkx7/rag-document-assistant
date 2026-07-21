package com.diplomski.rag.dto.chat;

import java.time.Instant;
import java.util.List;

public record ChatMessageResponse(
        String role,
        String content,
        List<SourceReference> sources,
        Instant createdAt
) {
}
