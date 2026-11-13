package com.anupam.claimsai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Outbox worker: polling cadence, batch size and retry backoff for pushing reports to the claim system. */
@ConfigurationProperties(prefix = "claims.outbox")
public record OutboxProperties(int pollIntervalMs, int batchSize, int maxAttempts, long backoffMillis,
                               String claimSystemUrl) {

    public OutboxProperties {
        pollIntervalMs = pollIntervalMs <= 0 ? 5000 : pollIntervalMs;
        batchSize = batchSize <= 0 ? 20 : batchSize;
        maxAttempts = maxAttempts <= 0 ? 5 : maxAttempts;
        backoffMillis = backoffMillis <= 0 ? 2000 : backoffMillis;
    }

    public boolean restConfigured() {
        return claimSystemUrl != null && !claimSystemUrl.isBlank();
    }
}
