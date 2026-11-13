package com.anupam.claimsai.outbox;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Default client when no external claim-system URL is configured: logs the event and fabricates an external id. */
public class MockClaimSystemClient implements ClaimSystemClient {

    private static final Logger log = LoggerFactory.getLogger(MockClaimSystemClient.class);

    @Override
    public String send(UUID claimId, String eventType, Map<String, Object> payload) {
        String externalId = "MOCK-" + claimId.toString().substring(0, 8).toUpperCase();
        log.info("Mock claim system received event {} for claim {}; assigned external id {}", eventType, claimId,
                externalId);
        return externalId;
    }
}
