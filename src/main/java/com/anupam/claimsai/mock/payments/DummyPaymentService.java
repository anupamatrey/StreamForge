package com.anupam.claimsai.mock.payments;

import java.util.Map;

import com.anupam.claimsai.entity.OutboxEvent;
import com.anupam.claimsai.entity.OutboxStatus;
import com.anupam.claimsai.exception.BadRequestException;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.mock.audit.MockAuditService;
import com.anupam.claimsai.mock.claimscenter.ExternalClaimStatus;
import com.anupam.claimsai.mock.claimscenter.MockClaimsCenterClaim;
import com.anupam.claimsai.mock.claimscenter.MockClaimsCenterRepository;
import com.anupam.claimsai.repository.OutboxEventRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "claims.demo", name = "enabled", havingValue = "true")
public class DummyPaymentService {

    private final MockClaimsCenterRepository claims;
    private final DummyPaymentRepository payments;
    private final PaymentProvider provider;
    private final OutboxEventRepository outbox;
    private final MockAuditService audit;

    public DummyPaymentService(MockClaimsCenterRepository claims, DummyPaymentRepository payments,
                               PaymentProvider provider, OutboxEventRepository outbox, MockAuditService audit) {
        this.claims = claims;
        this.payments = payments;
        this.provider = provider;
        this.outbox = outbox;
        this.audit = audit;
    }

    @Transactional
    public PaymentResponse initiate(PaymentInitiationRequest request) {
        MockClaimsCenterClaim claim = claims.findByExternalClaimReferenceForUpdate(request.externalClaimReference())
                .orElseThrow(() -> new NotFoundException("External claim not found: " + request.externalClaimReference()));
        validateApprovedSettlement(claim, request);
        DummyPayment payment = provider.initiate(claim, request.idempotencyKey());
        claim.setStatus(ExternalClaimStatus.PAYMENT_PENDING);
        claim.setPaymentReference(payment.getPaymentReference());
        claim.setPaymentStatus(payment.getStatus());
        claim.setLatestError(null);
        claims.save(claim);
        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(String paymentReference) {
        return PaymentResponse.from(provider.get(paymentReference));
    }

    @Transactional
    public PaymentResponse complete(String paymentReference) {
        return finish(paymentReference, DummyPaymentStatus.SUCCEEDED, null);
    }

    @Transactional
    public PaymentResponse fail(String paymentReference, String reason) {
        return finish(paymentReference, DummyPaymentStatus.FAILED,
                reason == null || reason.isBlank() ? "Simulated payment failure" : reason);
    }

    private PaymentResponse finish(String paymentReference, DummyPaymentStatus status, String error) {
        DummyPayment payment = payments.findByPaymentReferenceForUpdate(paymentReference)
                .orElseThrow(() -> new NotFoundException("Payment not found: " + paymentReference));
        if (payment.getStatus() == status) {
            return PaymentResponse.from(payment);
        }
        if (payment.getStatus() == DummyPaymentStatus.SUCCEEDED) {
            throw new ConflictException("Succeeded payment cannot be changed");
        }
        payment.setStatus(status);
        payment.setLastError(error);
        payments.save(payment);
        audit.record("PAYMENT", payment.getPaymentReference(), "PAYMENT_" + status.name(),
                Map.of("externalClaimReference", payment.getExternalClaimReference()));
        publishPaymentStatus(payment);
        return PaymentResponse.from(payment);
    }

    private void validateApprovedSettlement(MockClaimsCenterClaim claim, PaymentInitiationRequest request) {
        if (claim.getStatus() != ExternalClaimStatus.SETTLEMENT_APPROVED
                && claim.getStatus() != ExternalClaimStatus.PAYMENT_PENDING) {
            throw new ConflictException("Payment requires an approved settlement");
        }
        if (claim.getSettlementAmount() == null || claim.getSettlementAmount().compareTo(request.amount()) != 0
                || !claim.getSettlementCurrency().equals(request.currency())
                || !claim.getCustomerReference().equals(request.customerReference())) {
            throw new BadRequestException("Payment request does not match the approved settlement");
        }
    }

    private void publishPaymentStatus(DummyPayment payment) {
        String key = "mock-payment-status:" + payment.getPaymentReference() + ":" + payment.getStatus();
        if (outbox.findByIdempotencyKey(key).isPresent()) {
            return;
        }
        MockClaimsCenterClaim claim = claims.findByExternalClaimReference(payment.getExternalClaimReference())
                .orElseThrow(() -> new NotFoundException("External claim not found: " + payment.getExternalClaimReference()));
        OutboxEvent event = new OutboxEvent();
        event.setClaimId(claim.getWorkbenchClaimId());
        event.setEventType("MOCK_PAYMENT_STATUS_CHANGED");
        event.setIdempotencyKey(key);
        event.setStatus(OutboxStatus.PENDING);
        event.setPayload(Map.of("externalClaimReference", payment.getExternalClaimReference(),
                "paymentReference", payment.getPaymentReference(), "paymentStatus", payment.getStatus().name()));
        try {
            outbox.save(event);
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent callback produced the same durable status event.
        }
    }
}
