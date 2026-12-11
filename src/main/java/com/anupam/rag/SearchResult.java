package com.anupam.rag;

import io.qdrant.client.grpc.JsonWithInt.Value;
import io.qdrant.client.grpc.Points.ScoredPoint;

public record SearchResult(String itemName, double score, String description, String price) {
    static SearchResult fromPoint(ScoredPoint point, double score) {
        return new SearchResult(payloadString(point, "item_name"), score,
                payloadString(point, "description"), payloadString(point, "price"));
    }

    private static String payloadString(ScoredPoint point, String field) {
        Value value = point.getPayloadMap().get(field);
        if (value == null || value.getKindCase() != Value.KindCase.STRING_VALUE) {
            throw new IllegalStateException("Search result is missing string payload field: " + field);
        }
        return value.getStringValue();
    }
}
