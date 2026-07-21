package com.diplomski.rag.dto.chat;

import jakarta.validation.constraints.NotBlank;

public record AskRequest(
        @NotBlank String question,
        Long conversationId
) {
}
