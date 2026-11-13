package com.anupam.claimsai.mock;

import java.util.Map;

import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.mock.audit.MockAuditService;
import com.anupam.claimsai.mock.claimscenter.ExternalClaimStatus;
import com.anupam.claimsai.mock.claimscenter.MockClaimsCenterClaim;
import com.anupam.claimsai.mock.claimscenter.MockClaimsCenterRepository;
import com.anupam.claimsai.mock.payments.DummyPayment;
import com.anupam.claimsai.mock.payments.DummyPaymentRepository;
import com.anupam.claimsai.mock.payments.DummyPaymentStatus;
import com.anupam.claimsai.mock.payments.DummyPaymentService;
import com.anupam.claimsai.mock.payments.PaymentInitiationRequest;
import com.anupam.claimsai.pipeline.ClaimStatusService;
import com.anupam.claimsai.repository.ClaimRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(prefix = "claims.demo", name = "enabled", havingValue = "true")
public class MockOutboxEventConsumer {

    private final MockClaimsCenterRepository externalClaims;
    private final DummyPaymentRepository payments;
    private final DummyPaymentService paymentService;
    private final ClaimRepository workbenchClaims;
    private final ClaimStatusService claimStatus;
    private final MockAuditService audit;

    public MockOutboxEventConsumer(MockClaimsCenterRepository externalClaims, DummyPaymentRepository payments,
                                   DummyPaymentService paymentService, ClaimRepository workbenchClaims,
                                   ClaimStatusService claimStatus, MockAuditService audit) {
        this.externalClaims = externalClaims;
        this.payments = payments;
        this.paymentService = paymentService;
        this.workbenchClaims = workbenchClaims;
        this.claimStatus = claimStatus;
        this.audit = audit;
    }

    @Transactional
    public void handle(String eventType, Map<String, Object> payload) {
        if ("MOCK_SETTLEMENT_APPROVED".equals(eventType)) {
            initiatePayment(payload.get("externalClaimReference").toString());
        } else if ("MOCK_PAYMENT_STATUS_CHANGED".equals(eventType)) {
            applyPaymentStatus(payload.get("paymentReference").toString());
        }
    }

    private void initiatePayment(String externalClaimReference) {
        MockClaimsCenterClaim claim = externalClaims.findByExternalClaimReferenceForUpdate(externalClaimReference)
                .orElseThrow(() -> new NotFoundException("External claim not found: " + externalClaimReference));
        if (claim.getPaymentReference() != null) {
            return;
        }
        if (claim.getStatus() != ExternalClaimStatus.SETTLEMENT_APPROVED) {
            throw new ConflictException("Cannot initiate payment while external claim is " + claim.getStatus());
        }
        paymentService.initiate(new PaymentInitiationRequest(claim.getExternalClaimReference(),
                claim.getCustomerReference(), claim.getSettlementAmount(), claim.getSettlementCurrency(),
                "payment:" + claim.getExternalClaimReference() + ":v" + claim.getReportVersion()));
    }

    private void applyPaymentStatus(String paymentReference) {
        DummyPayment payment = payments.findByPaymentReference(paymentReference)
                .orElseThrow(() -> new NotFoundException("Payment not found: " + paymentReference));
        MockClaimsCenterClaim externalClaim = externalClaims
                .findByExternalClaimReferenceForUpdate(payment.getExternalClaimReference())
                .orElseThrow(() -> new NotFoundException("External claim not found: "
                        + payment.getExternalClaimReference()));
        externalClaim.setPaymentStatus(payment.getStatus());
        externalClaim.setLatestError(payment.getLastError());
        externalClaim.setPaymentReference(payment.getPaymentReference());
        if (payment.getStatus() == DummyPaymentStatus.SUCCEEDED) {
            externalClaim.setStatus(ExternalClaimStatus.PAID);
            closeWorkbenchClaim(externalClaim);
        } else if (payment.getStatus() == DummyPaymentStatus.FAILED) {
            externalClaim.setStatus(ExternalClaimStatus.PAYMENT_PENDING);
        }
        externalClaims.save(externalClaim);
        audit.record("CLAIMS_CENTER", externalClaim.getExternalClaimReference(),
                "PAYMENT_STATUS_" + payment.getStatus().name(), Map.of("paymentReference", paymentReference));
    }

    private void closeWorkbenchClaim(MockClaimsCenterClaim externalClaim) {
        Claim claim = workbenchClaims.findById(externalClaim.getWorkbenchClaimId())
                .orElseThrow(() -> new NotFoundException("Claim not found: " + externalClaim.getWorkbenchClaimId()));
        if (claim.getStatus() != ClaimStatus.CLOSED) {
            claimStatus.transition(claim.getId(), ClaimStatus.CLOSED);
            audit.record("WORKBENCH_CLAIM", claim.getId().toString(), "CLAIM_CLOSED",
                    Map.of("externalClaimReference", externalClaim.getExternalClaimReference()));
        }
    }
}
