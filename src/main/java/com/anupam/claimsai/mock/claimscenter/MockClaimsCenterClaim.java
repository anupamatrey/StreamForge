package com.anupam.claimsai.mock.claimscenter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.entity.LineOfBusiness;
import com.anupam.claimsai.mock.payments.DummyPaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "mock_claim_center_claim", uniqueConstraints = {
        @UniqueConstraint(columnNames = "external_claim_reference"),
        @UniqueConstraint(columnNames = "idempotency_key"),
        @UniqueConstraint(columnNames = {"workbench_claim_id", "report_version"})
})
@Getter
@Setter
@NoArgsConstructor
public class MockClaimsCenterClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID workbenchClaimId;

    @Column(nullable = false)
    private UUID reportId;

    @Column(nullable = false)
    private int reportVersion;

    @Column(nullable = false)
    private String idempotencyKey;

    @Column(nullable = false)
    private String externalClaimReference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExternalClaimStatus status = ExternalClaimStatus.REGISTERED;

    @Column(nullable = false)
    private String policyNumber;

    @Column(nullable = false)
    private String customerReference;

    @Column(columnDefinition = "text")
    private String lossDetails;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LineOfBusiness businessLine;

    @Column(columnDefinition = "text")
    private String reportNarrative;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> relevantFindings = Map.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> documentSummaries = Map.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> supportingDocumentReferences = Map.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> approvedReport = Map.of();

    @Column(precision = 12, scale = 2)
    private BigDecimal settlementAmount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 3, columnDefinition = "char(3)")
    private String settlementCurrency;
    private String settlementAdjusterId;

    @Column(columnDefinition = "text")
    private String settlementComment;

    @Column(columnDefinition = "text")
    private String rejectionReason;

    private String paymentReference;

    @Enumerated(EnumType.STRING)
    private DummyPaymentStatus paymentStatus;

    private String latestError;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
