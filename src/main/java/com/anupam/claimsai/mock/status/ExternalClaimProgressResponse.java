package com.anupam.claimsai.mock.status;

import java.util.UUID;

import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.OutboxStatus;
import com.anupam.claimsai.mock.claimscenter.ExternalClaimStatus;
import com.anupam.claimsai.mock.payments.DummyPaymentStatus;

public record ExternalClaimProgressResponse(String simulation, UUID claimId, ClaimStatus workbenchStatus,
                                            String externalClaimReference, OutboxStatus deliveryState,
                                            ExternalClaimStatus settlementState, String paymentReference,
                                            DummyPaymentStatus paymentStatus, String latestError) {
}
