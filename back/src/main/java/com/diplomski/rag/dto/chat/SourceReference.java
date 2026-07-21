package com.diplomski.rag.dto.chat;

public record SourceReference(
        Long documentId,
        String documentName,
        Integer chunkIndex,
        String excerpt
) {
}
