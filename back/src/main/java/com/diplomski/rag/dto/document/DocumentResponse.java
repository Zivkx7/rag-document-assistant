package com.diplomski.rag.dto.document;

import com.diplomski.rag.domain.Document;
import com.diplomski.rag.domain.DocumentStatus;

import java.time.Instant;

public record DocumentResponse(
        Long id,
        String originalFilename,
        Long sizeBytes,
        DocumentStatus status,
        String failureReason,
        Integer chunkCount,
        String uploadedBy,
        Instant createdAt
) {
    public static DocumentResponse from(Document document) {
        return new DocumentResponse(
                document.getId(),
                document.getOriginalFilename(),
                document.getSizeBytes(),
                document.getStatus(),
                document.getFailureReason(),
                document.getChunkCount(),
                document.getUploadedBy().getUsername(),
                document.getCreatedAt()
        );
    }
}
