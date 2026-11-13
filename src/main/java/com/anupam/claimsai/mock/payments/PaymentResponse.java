package com.anupam.claimsai.mock.payments;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(String simulation, UUID id, String paymentReference, String externalClaimReference,
                              String customerReference, BigDecimal amount, String currency, DummyPaymentStatus status,
                              String lastError, Instant createdAt, Instant updatedAt) {

    public static PaymentResponse from(DummyPayment p) {
        return new PaymentResponse("SIMULATED_PAYMENT_API", p.getId(), p.getPaymentReference(),
                p.getExternalClaimReference(), p.getCustomerReference(), p.getAmount(), p.getCurrency(),
                p.getStatus(), p.getLastError(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
