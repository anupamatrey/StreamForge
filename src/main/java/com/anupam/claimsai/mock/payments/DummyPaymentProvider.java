package com.anupam.claimsai.mock.payments;

import java.util.Map;

import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.mock.audit.MockAuditService;
import com.anupam.claimsai.mock.claimscenter.MockClaimsCenterClaim;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "claims.demo", name = "enabled", havingValue = "true")
public class DummyPaymentProvider implements PaymentProvider {

    private final DummyPaymentRepository payments;
    private final MockAuditService audit;

    public DummyPaymentProvider(DummyPaymentRepository payments, MockAuditService audit) {
        this.payments = payments;
        this.audit = audit;
    }

    @Override
    @Transactional
    public DummyPayment initiate(MockClaimsCenterClaim claim, String idempotencyKey) {
        return payments.findByIdempotencyKey(idempotencyKey).orElseGet(() -> {
            if (payments.findByExternalClaimReference(claim.getExternalClaimReference()).isPresent()) {
                throw new ConflictException("Payment already exists for external claim "
                        + claim.getExternalClaimReference());
            }
            DummyPayment payment = new DummyPayment();
            payment.setPaymentReference("PAY-" + claim.getExternalClaimReference().replace("MCC-", ""));
            payment.setExternalClaimReference(claim.getExternalClaimReference());
            payment.setCustomerReference(claim.getCustomerReference());
            payment.setAmount(claim.getSettlementAmount());
            payment.setCurrency(claim.getSettlementCurrency());
            payment.setIdempotencyKey(idempotencyKey);
            payment.setDummyPaymentToken("dummy-token-" + claim.getExternalClaimReference());
            DummyPayment saved = payments.save(payment);
            audit.record("PAYMENT", saved.getPaymentReference(), "PAYMENT_INITIATED",
                    Map.of("externalClaimReference", claim.getExternalClaimReference(), "status", saved.getStatus().name()));
            return saved;
        });
    }

    @Override
    @Transactional(readOnly = true)
    public DummyPayment get(String paymentReference) {
        return payments.findByPaymentReference(paymentReference)
                .orElseThrow(() -> new NotFoundException("Payment not found: " + paymentReference));
    }
}
