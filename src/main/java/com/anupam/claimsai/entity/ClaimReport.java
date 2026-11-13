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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "claim_report", uniqueConstraints = @UniqueConstraint(columnNames = {"claim_id", "version"}))
@Getter
@Setter
@NoArgsConstructor
public class ClaimReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID claimId;

    @Column(nullable = false)
    private int version;

    private UUID runId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportStatus status = ReportStatus.DRAFT;

    @Column(columnDefinition = "text")
    private String narrative;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> reportJson;

    @Column(precision = 4, scale = 3)
    private BigDecimal overallConfidence;

    @Enumerated(EnumType.STRING)
    private TriageCategory triageCategory;

    @Column(precision = 12, scale = 2)
    private BigDecimal estimatedCostMin;

    @Column(precision = 12, scale = 2)
    private BigDecimal estimatedCostMax;

    private Boolean totalLossLikely;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
