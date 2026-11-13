package com.anupam.claimsai.outbox;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.config.OutboxProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/** POSTs the outbox event to a configured external claim-system endpoint. */
public class RestClaimSystemClient implements ClaimSystemClient {

    private static final Logger log = LoggerFactory.getLogger(RestClaimSystemClient.class);

    private final OutboxProperties props;
    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper mapper = JsonMapper.builder().build();

    public RestClaimSystemClient(OutboxProperties props) {
        this.props = props;
        log.info("Using RestClaimSystemClient targeting {}", props.claimSystemUrl());
    }

    @Override
    public String send(UUID claimId, String eventType, Map<String, Object> payload) {
        String body = mapper.writeValueAsString(Map.of("claimId", claimId.toString(), "eventType", eventType,
                "payload", payload));
        HttpRequest request = HttpRequest.newBuilder(URI.create(props.claimSystemUrl()))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ClaimSystemException("I/O error calling claim system: " + e.getClass().getSimpleName(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ClaimSystemException("Interrupted while calling claim system", e);
        }
        if (response.statusCode() >= 300) {
            throw new ClaimSystemException("Claim system rejected the request (HTTP " + response.statusCode() + ")");
        }
        return extractExternalId(response.body(), claimId);
    }

    private String extractExternalId(String responseBody, UUID claimId) {
        try {
            String id = mapper.readTree(responseBody).path("externalClaimId").asString(null);
            return id != null ? id : claimId.toString();
        } catch (RuntimeException e) {
            return claimId.toString();
        }
    }
}
