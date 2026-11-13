package com.anupam.claimsai.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "document_extraction")
@Getter
@Setter
@NoArgsConstructor
public class DocumentExtraction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID fileId;

    private UUID runId;
    private Integer pageCount;

    @Column(nullable = false)
    private boolean ocrUsed;

    @Column(columnDefinition = "text")
    private String fullText;

    private String language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentValidationStatus validationStatus = DocumentValidationStatus.PENDING;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
