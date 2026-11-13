package com.anupam.claimsai.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "image_analysis")
@Getter
@Setter
@NoArgsConstructor
public class ImageAnalysis {

    // Shares its primary key with claim_file.id (one analysis per photo).
    @Id
    private UUID fileId;

    private UUID runId;
    private Integer widthPx;
    private Integer heightPx;

    @Column(precision = 4, scale = 3)
    private BigDecimal qualityScore;

    @Column(name = "is_usable")
    private Boolean usable;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> qualityIssues;

    @Enumerated(EnumType.STRING)
    private ShotType shotType;

    private Instant captureTime;

    @Column(precision = 9, scale = 6)
    private BigDecimal gpsLat;

    @Column(precision = 9, scale = 6)
    private BigDecimal gpsLon;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> exif;

    private String perceptualHash;

    @Column(precision = 4, scale = 3)
    private BigDecimal aiGeneratedScore;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
