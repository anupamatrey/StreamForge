package com.anupam.claimsai.mock.claimscenter;

import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.entity.OutboxEvent;
import com.anupam.claimsai.entity.OutboxStatus;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.mock.audit.MockAuditService;
import com.anupam.claimsai.repository.OutboxEventRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "claims.demo", name = "enabled", havingValue = "true")
public class MockClaimsCenterService {

    private final MockClaimsCenterRepository claims;
    private final OutboxEventRepository outbox;
    private final MockAuditService audit;

    public MockClaimsCenterService(MockClaimsCenterRepository claims, OutboxEventRepository outbox,
                                   MockAuditService audit) {
        this.claims = claims;
        this.outbox = outbox;
        this.audit = audit;
    }

    @Transactional
    public MockClaimResponse register(MockClaimRegistrationRequest request) {
        MockClaimsCenterClaim claim = claims.findByIdempotencyKey(request.idempotencyKey()).orElseGet(() -> {
            MockClaimsCenterClaim c = new MockClaimsCenterClaim();
            c.setWorkbenchClaimId(request.workbenchClaimId());
            c.setReportId(request.reportId());
            c.setReportVersion(request.reportVersion());
            c.setIdempotencyKey(request.idempotencyKey());
            c.setExternalClaimReference(externalReference(request.workbenchClaimId(), request.reportVersion()));
            c.setPolicyNumber(request.policyNumber());
            c.setCustomerReference(request.customerReference());
            c.setLossDetails(request.lossDetails());
            c.setBusinessLine(request.businessLine());
            c.setReportNarrative(request.reportNarrative());
            c.setRelevantFindings(safeMap(request.relevantFindings()));
            c.setDocumentSummaries(safeMap(request.documentSummaries()));
            c.setSupportingDocumentReferences(safeMap(request.supportingDocumentReferences()));
            c.setApprovedReport(safeMap(request.approvedReport()));
            return claims.save(c);
        });
        audit.record("CLAIMS_CENTER", claim.getExternalClaimReference(), "CLAIM_REGISTERED",
                Map.of("workbenchClaimId", claim.getWorkbenchClaimId().toString(),
                        "reportVersion", claim.getReportVersion()));
        return MockClaimResponse.from(claim);
    }

    @Transactional(readOnly = true)
    public Page<MockClaimResponse> list(Pageable pageable) {
        return claims.findAll(pageable).map(MockClaimResponse::from);
    }

    @Transactional(readOnly = true)
    public MockClaimResponse get(String externalClaimReference) {
        return MockClaimResponse.from(claims.findByExternalClaimReference(externalClaimReference)
                .orElseThrow(() -> new NotFoundException("External claim not found: " + externalClaimReference)));
    }

    @Transactional
    public MockClaimResponse approve(String externalClaimReference, SettlementApprovalRequest request) {
        MockClaimsCenterClaim claim = claims.findByExternalClaimReferenceForUpdate(externalClaimReference)
                .orElseThrow(() -> new NotFoundException("External claim not found: " + externalClaimReference));
        if (claim.getStatus() == ExternalClaimStatus.REJECTED || claim.getStatus() == ExternalClaimStatus.PAID) {
            throw new ConflictException("Settlement cannot be approved while claim is " + claim.getStatus());
        }
        claim.setStatus(ExternalClaimStatus.SETTLEMENT_APPROVED);
        claim.setSettlementAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
        claim.setSettlementCurrency(request.currency());
        claim.setSettlementAdjusterId(request.adjusterId());
        claim.setSettlementComment(request.comment());
        claim.setRejectionReason(null);
        claim.setLatestError(null);
        claims.save(claim);
        audit.record("CLAIMS_CENTER", claim.getExternalClaimReference(), "SETTLEMENT_APPROVED",
                Map.of("amount", claim.getSettlementAmount(), "currency", claim.getSettlementCurrency(),
                        "adjusterId", claim.getSettlementAdjusterId()));
        publishSettlementApproved(claim);
        return MockClaimResponse.from(claim);
    }

    @Transactional
    public MockClaimResponse reject(String externalClaimReference, SettlementRejectionRequest request) {
        MockClaimsCenterClaim claim = claims.findByExternalClaimReferenceForUpdate(externalClaimReference)
                .orElseThrow(() -> new NotFoundException("External claim not found: " + externalClaimReference));
        if (claim.getStatus() == ExternalClaimStatus.PAID) {
            throw new ConflictException("Paid claim cannot be rejected");
        }
        claim.setStatus(ExternalClaimStatus.REJECTED);
        claim.setRejectionReason(request.reason());
        claim.setSettlementAdjusterId(request.adjusterId());
        claims.save(claim);
        audit.record("CLAIMS_CENTER", claim.getExternalClaimReference(), "SETTLEMENT_REJECTED",
                Map.of("adjusterId", request.adjusterId(), "reason", request.reason()));
        return MockClaimResponse.from(claim);
    }

    private void publishSettlementApproved(MockClaimsCenterClaim claim) {
        String key = "mock-settlement-approved:" + claim.getExternalClaimReference() + ":v" + claim.getReportVersion();
        if (outbox.findByIdempotencyKey(key).isPresent()) {
            return;
        }
        OutboxEvent event = new OutboxEvent();
        event.setClaimId(claim.getWorkbenchClaimId());
        event.setReportId(claim.getReportId());
        event.setEventType("MOCK_SETTLEMENT_APPROVED");
        event.setIdempotencyKey(key);
        event.setStatus(OutboxStatus.PENDING);
        event.setPayload(Map.of("externalClaimReference", claim.getExternalClaimReference()));
        try {
            outbox.save(event);
        } catch (DataIntegrityViolationException ignored) {
            // Duplicate approval/event retry is safe because the idempotency key is unique.
        }
    }

    private static String externalReference(UUID workbenchClaimId, int version) {
        return "MCC-" + workbenchClaimId.toString().substring(0, 8).toUpperCase() + "-V" + version;
    }

    private static Map<String, Object> safeMap(Map<String, Object> map) {
        return map == null ? new LinkedHashMap<>() : map;
    }
}
