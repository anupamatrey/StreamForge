package com.anupam.claimsai.pipeline;

import static com.anupam.claimsai.entity.ClaimStatus.AWAITING_CUSTOMER;
import static com.anupam.claimsai.entity.ClaimStatus.CLOSED;
import static com.anupam.claimsai.entity.ClaimStatus.FAILED;
import static com.anupam.claimsai.entity.ClaimStatus.OPEN;
import static com.anupam.claimsai.entity.ClaimStatus.PENDING_REVIEW;
import static com.anupam.claimsai.entity.ClaimStatus.PROCESSING;
import static com.anupam.claimsai.entity.ClaimStatus.REPORT_READY;
import static com.anupam.claimsai.entity.ClaimStatus.SENT_TO_CLAIM_SYSTEM;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.exception.InvalidStatusTransitionException;

public final class ClaimStatusTransitions {

    private static final Map<ClaimStatus, Set<ClaimStatus>> ALLOWED = new EnumMap<>(ClaimStatus.class);

    static {
        ALLOWED.put(OPEN, Set.of(AWAITING_CUSTOMER, PROCESSING, CLOSED, FAILED));
        ALLOWED.put(AWAITING_CUSTOMER, Set.of(PROCESSING, CLOSED));
        ALLOWED.put(PROCESSING, Set.of(PENDING_REVIEW, AWAITING_CUSTOMER, FAILED));
        ALLOWED.put(PENDING_REVIEW, Set.of(REPORT_READY, PROCESSING, AWAITING_CUSTOMER, CLOSED));
        ALLOWED.put(REPORT_READY, Set.of(SENT_TO_CLAIM_SYSTEM, PENDING_REVIEW, PROCESSING));
        ALLOWED.put(SENT_TO_CLAIM_SYSTEM, Set.of(CLOSED));
        ALLOWED.put(FAILED, Set.of(PROCESSING));
        ALLOWED.put(CLOSED, Set.of());
    }

    private ClaimStatusTransitions() {
    }

    public static boolean canTransition(ClaimStatus from, ClaimStatus to) {
        return ALLOWED.get(from).contains(to);
    }

    public static void assertAllowed(ClaimStatus from, ClaimStatus to) {
        if (!canTransition(from, to)) {
            throw new InvalidStatusTransitionException("claim", from, to);
        }
    }
}
