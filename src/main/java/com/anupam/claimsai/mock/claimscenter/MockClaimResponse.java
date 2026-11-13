package com.anupam.claimsai.mock.claimscenter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.entity.LineOfBusiness;
import com.anupam.claimsai.mock.payments.DummyPaymentStatus;

public record MockClaimResponse(String simulation, UUID id, String externalClaimReference, UUID workbenchClaimId,
                                UUID reportId, int reportVersion, ExternalClaimStatus status, String policyNumber,
                                String customerReference, String lossDetails, LineOfBusiness businessLine,
                                String reportNarrative, Map<String, Object> relevantFindings,
                                Map<String, Object> documentSummaries,
                                Map<String, Object> supportingDocumentReferences,
                                BigDecimal settlementAmount, String settlementCurrency, String settlementAdjusterId,
                                String settlementComment, String rejectionReason, String paymentReference,
                                DummyPaymentStatus paymentStatus, String latestError, Instant createdAt,
                                Instant updatedAt) {

    public static MockClaimResponse from(MockClaimsCenterClaim c) {
        return new MockClaimResponse("SIMULATED_CLAIMS_CENTER", c.getId(), c.getExternalClaimReference(),
                c.getWorkbenchClaimId(), c.getReportId(), c.getReportVersion(), c.getStatus(), c.getPolicyNumber(),
                c.getCustomerReference(), c.getLossDetails(), c.getBusinessLine(), c.getReportNarrative(),
                c.getRelevantFindings(), c.getDocumentSummaries(), c.getSupportingDocumentReferences(),
                c.getSettlementAmount(), c.getSettlementCurrency(), c.getSettlementAdjusterId(),
                c.getSettlementComment(), c.getRejectionReason(), c.getPaymentReference(), c.getPaymentStatus(),
                c.getLatestError(), c.getCreatedAt(), c.getUpdatedAt());
    }
}
