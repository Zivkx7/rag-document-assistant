package com.diplomski.rag.service;

import com.diplomski.rag.domain.Document;
import com.diplomski.rag.domain.DocumentStatus;
import com.diplomski.rag.domain.User;
import com.diplomski.rag.dto.document.DocumentResponse;
import com.diplomski.rag.exception.ApiException;
import com.diplomski.rag.repository.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final DocumentRepository documentRepository;
    private final FileStorageService fileStorageService;
    private final DocumentIngestionService ingestionService;
    private final VectorStore vectorStore;

    public DocumentService(
            DocumentRepository documentRepository,
            FileStorageService fileStorageService,
            DocumentIngestionService ingestionService,
            VectorStore vectorStore
    ) {
        this.documentRepository = documentRepository;
        this.fileStorageService = fileStorageService;
        this.ingestionService = ingestionService;
        this.vectorStore = vectorStore;
    }

    @Transactional
    public DocumentResponse upload(MultipartFile file, User uploadedBy) {
        FileStorageService.StoredFile stored = fileStorageService.store(file);

        Document document = new Document();
        document.setOriginalFilename(stored.originalFilename());
        document.setStoredFilename(stored.storedFilename());
        document.setSizeBytes(stored.sizeBytes());
        document.setStatus(DocumentStatus.UPLOADED);
        document.setUploadedBy(uploadedBy);

        document = documentRepository.save(document);

        ingestionService.ingestAsync(document.getId(), stored.path(), stored.originalFilename());

        return DocumentResponse.from(document);
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> listAll() {
        return documentRepository.findAllWithUploadedBy().stream()
                .map(DocumentResponse::from)
                .toList();
    }

    @Transactional
    public void delete(Long documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> ApiException.notFound("Dokument nije pronadjen: " + documentId));

        try {
            vectorStore.delete("documentId == " + documentId);
        } catch (Exception e) {
            log.warn("Neuspesno brisanje embedding-a za dokument {}: {}", documentId, e.getMessage());
        }

        fileStorageService.delete(document.getStoredFilename());
        documentRepository.delete(document);
    }
}
