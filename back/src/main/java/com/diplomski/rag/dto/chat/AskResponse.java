package com.diplomski.rag.dto.chat;

import java.util.List;

public record AskResponse(
        String answer,
        List<SourceReference> sources
) {
}
