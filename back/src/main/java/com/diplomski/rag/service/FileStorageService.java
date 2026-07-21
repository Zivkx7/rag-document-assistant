package com.diplomski.rag.service;

import com.diplomski.rag.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class FileStorageService {

    private final Path uploadDir;

    public FileStorageService(@Value("${app.storage.upload-dir}") String uploadDir) {
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.uploadDir);
        } catch (IOException e) {
            throw new IllegalStateException("Ne mogu da kreiram direktorijum za upload: " + this.uploadDir, e);
        }
    }

    public StoredFile store(MultipartFile file) {
        if (file.isEmpty()) {
            throw ApiException.badRequest("Fajl je prazan");
        }
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || !originalFilename.toLowerCase().endsWith(".pdf")) {
            throw ApiException.badRequest("Dozvoljen je samo upload PDF fajlova");
        }

        String storedFilename = UUID.randomUUID() + ".pdf";
        Path target = uploadDir.resolve(storedFilename);

        try {
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Neuspesno cuvanje fajla: " + originalFilename, e);
        }

        return new StoredFile(originalFilename, storedFilename, target, file.getSize());
    }

    public Path resolve(String storedFilename) {
        return uploadDir.resolve(storedFilename);
    }

    public void delete(String storedFilename) {
        try {
            Files.deleteIfExists(uploadDir.resolve(storedFilename));
        } catch (IOException e) {
            throw new IllegalStateException("Neuspesno brisanje fajla: " + storedFilename, e);
        }
    }

    public record StoredFile(String originalFilename, String storedFilename, Path path, long sizeBytes) {
    }
}
