package com.anupam.claimsai.mock.claimscenter;

import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.entity.LineOfBusiness;
import com.anupam.claimsai.outbox.ClaimSystemClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "claims.demo", name = "enabled", havingValue = "true")
public class DemoClaimSystemGateway implements ClaimSystemClient {

    private final MockClaimsCenterService claimsCenter;

    public DemoClaimSystemGateway(MockClaimsCenterService claimsCenter) {
        this.claimsCenter = claimsCenter;
    }

    @Override
    public String send(UUID claimId, String eventType, Map<String, Object> payload) {
        MockClaimResponse response = claimsCenter.register(new MockClaimRegistrationRequest(
                claimId,
                UUID.fromString(required(payload, "reportId")),
                number(payload.get("version")).intValue(),
                required(payload, "idempotencyKey"),
                required(payload, "policyNumber"),
                required(payload, "customerReference"),
                (String) payload.get("lossDetails"),
                LineOfBusiness.valueOf(required(payload, "businessLine")),
                (String) payload.get("reportNarrative"),
                map(payload.get("relevantFindings")),
                map(payload.get("documentSummaries")),
                map(payload.get("supportingDocumentReferences")),
                map(payload.get("approvedReport"))));
        return response.externalClaimReference();
    }

    private static String required(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (value == null || value.toString().isBlank()) {
            throw new IllegalArgumentException("Missing outbox payload field: " + key);
        }
        return value.toString();
    }

    private static Number number(Object value) {
        if (value instanceof Number n) {
            return n;
        }
        return Integer.parseInt(value.toString());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : Map.of();
    }
}
