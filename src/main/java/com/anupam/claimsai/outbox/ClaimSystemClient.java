package com.anupam.claimsai.outbox;

import java.util.UUID;

/** Pushes an approved claim report to the external claim system. */
public interface ClaimSystemClient {

    /** Sends the event payload; returns the external claim system's identifier for this claim. */
    String send(UUID claimId, String eventType, java.util.Map<String, Object> payload);
}
