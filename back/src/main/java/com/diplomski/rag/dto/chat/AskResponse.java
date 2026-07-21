package com.diplomski.rag.dto.chat;

import java.util.List;

public record AskResponse(
        Long conversationId,
        String answer,
        List<SourceReference> sources
) {
}
