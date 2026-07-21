package com.diplomski.rag.service;

import com.diplomski.rag.domain.DocumentStatus;
import com.diplomski.rag.repository.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.FileSystemResource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.List;

/**
 * Parsira PDF po stranama, deli ga na chunk-ove, obelezava svaki chunk
 * metapodacima izvornog dokumenta i upisuje embedding-e u pgvector.
 */
@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final VectorStore vectorStore;
    private final DocumentRepository documentRepository;
    private final TokenTextSplitter textSplitter = new TokenTextSplitter();

    public DocumentIngestionService(VectorStore vectorStore, DocumentRepository documentRepository) {
        this.vectorStore = vectorStore;
        this.documentRepository = documentRepository;
    }

    @Async
    public void ingestAsync(Long documentId, Path filePath, String originalFilename) {
        try {
            markStatus(documentId, DocumentStatus.PROCESSING, null, null);

            PagePdfDocumentReader reader = new PagePdfDocumentReader(new FileSystemResource(filePath));
            List<org.springframework.ai.document.Document> pages = reader.get();
            List<org.springframework.ai.document.Document> chunks = textSplitter.apply(pages);

            for (int i = 0; i < chunks.size(); i++) {
                org.springframework.ai.document.Document chunk = chunks.get(i);
                chunk.getMetadata().put("documentId", documentId);
                chunk.getMetadata().put("documentName", originalFilename);
                chunk.getMetadata().put("chunkIndex", i);
            }

            vectorStore.add(chunks);

            markStatus(documentId, DocumentStatus.INDEXED, null, chunks.size());
            log.info("Dokument {} indeksiran, {} chunk-ova", documentId, chunks.size());
        } catch (Exception e) {
            log.error("Greska pri obradi dokumenta {}", documentId, e);
            markStatus(documentId, DocumentStatus.FAILED, truncate(e.getMessage()), null);
        }
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 1000 ? message.substring(0, 1000) + "..." : message;
    }

    @Transactional
    void markStatus(Long documentId, DocumentStatus status, String failureReason, Integer chunkCount) {
        documentRepository.findById(documentId).ifPresent(document -> {
            document.setStatus(status);
            document.setFailureReason(failureReason);
            if (chunkCount != null) {
                document.setChunkCount(chunkCount);
            }
            documentRepository.save(document);
        });
    }
}
