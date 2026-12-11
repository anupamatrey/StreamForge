package com.anupam.rag;

import io.qdrant.client.grpc.Common.PointId;
import io.qdrant.client.grpc.Points.ScoredPoint;

import java.util.*;

public record SearchResponse(String query, List<SearchResult> results) {
    private static final int RRF_K = 60;

    public SearchResponse {
        results = List.copyOf(results);
    }

    static SearchResponse fromPoints(String query, List<ScoredPoint> dense, List<ScoredPoint> bm25, int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("Search limit must be positive");
        }
        Map<PointId, RankedPoint> ranked = new LinkedHashMap<>();
        addRanking(ranked, dense);
        addRanking(ranked, bm25);
        List<SearchResult> results = ranked.values().stream()
                .sorted(Comparator.comparingDouble((RankedPoint point) -> point.score).reversed())
                .limit(limit)
                .map(point -> SearchResult.fromPoint(point.point, point.score))
                .toList();
        return new SearchResponse(query, results);
    }

    private static void addRanking(Map<PointId, RankedPoint> ranked, List<ScoredPoint> points) {
        Set<PointId> seen = new HashSet<>();
        for (int i = 0; i < points.size(); i++) {
            ScoredPoint point = points.get(i);
            if (!point.hasId() || point.getId().getPointIdOptionsCase() == PointId.PointIdOptionsCase.POINTIDOPTIONS_NOT_SET) {
                throw new IllegalStateException("Search result is missing a point ID");
            }
            if (!seen.add(point.getId())) {
                throw new IllegalStateException("Search ranking contains a duplicate point ID");
            }
            RankedPoint entry = ranked.computeIfAbsent(point.getId(), ignored -> new RankedPoint(point));
            entry.score += 1.0 / (RRF_K + i + 1);
        }
    }

    private static final class RankedPoint {
        private final ScoredPoint point;
        private double score;

        private RankedPoint(ScoredPoint point) {
            this.point = point;
        }
    }
}
