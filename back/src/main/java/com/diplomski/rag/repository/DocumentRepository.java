package com.diplomski.rag.repository;

import com.diplomski.rag.domain.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    @Query("select d from Document d join fetch d.uploadedBy order by d.createdAt desc")
    List<Document> findAllWithUploadedBy();
}
