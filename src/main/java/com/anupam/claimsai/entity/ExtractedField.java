package com.anupam.claimsai.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "extracted_field")
@Getter
@Setter
@NoArgsConstructor
public class ExtractedField {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID documentId;

    @Column(nullable = false)
    private String fieldName;

    private String rawValue;
    private String normalizedValue;

    @Column(precision = 4, scale = 3)
    private BigDecimal confidence;

    private Integer pageNumber;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> bbox;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FieldValidationStatus validationStatus = FieldValidationStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FieldReviewStatus reviewStatus = FieldReviewStatus.PENDING;

    private String correctedValue;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
