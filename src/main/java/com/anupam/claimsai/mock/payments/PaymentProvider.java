package com.anupam.claimsai.mock.payments;

import com.anupam.claimsai.mock.claimscenter.MockClaimsCenterClaim;

public interface PaymentProvider {

    DummyPayment initiate(MockClaimsCenterClaim claim, String idempotencyKey);

    DummyPayment get(String paymentReference);
}
