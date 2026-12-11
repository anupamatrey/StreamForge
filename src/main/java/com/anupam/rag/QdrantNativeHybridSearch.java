package com.anupam.rag;

import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.Points.Fusion;
import io.qdrant.client.grpc.Points.PrefetchQuery;
import io.qdrant.client.grpc.Points.QueryPoints;
import io.qdrant.client.grpc.Points.ScoredPoint;
import io.qdrant.client.grpc.Points.Document;
import io.qdrant.client.grpc.Points.WithPayloadSelector;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;

import static io.qdrant.client.QueryFactory.fusion;
import static io.qdrant.client.QueryFactory.nearest;

/**
 * Qdrant-native hybrid search: one request with a dense prefetch and a BM25 prefetch, fused on the server by RRF.
 * Qdrant runs both prefetches and the fusion, so only one round trip is made. Selected with
 * {@code qdrant.hybrid-mode=native}; the client-side path in {@link QdrantService#retrieve} is unchanged.
 */
public final class QdrantNativeHybridSearch {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(120);

    private QdrantNativeHybridSearch() {
    }

    public static List<ScoredPoint> search(QdrantClient client, String queryText, int limit, Float denseScoreThreshold)
            throws ExecutionException, InterruptedException {
        return client.queryAsync(buildQuery(queryText, limit, denseScoreThreshold), REQUEST_TIMEOUT).get();
    }

    /**
     * Builds the fused query. The dense prefetch uses the unnamed vector and honours the score threshold; the BM25
     * prefetch uses the sparse vector without a threshold, matching the client-side path.
     */
    static QueryPoints buildQuery(String queryText, int limit, Float denseScoreThreshold) {
        if (queryText == null || queryText.isBlank()) {
            throw new IllegalArgumentException("Search query must not be blank");
        }
        if (limit <= 0) {
            throw new IllegalArgumentException("Search limit must be positive");
        }
        int candidates = limit * 3;

        PrefetchQuery.Builder dense = PrefetchQuery.newBuilder()
                .setQuery(nearest(Document.newBuilder()
                        .setText(queryText)
                        .setModel(MenuItems.MODEL)
                        .build()))
                .setLimit(candidates);
        if (denseScoreThreshold != null) {
            dense.setScoreThreshold(denseScoreThreshold);
        }

        PrefetchQuery.Builder bm25 = PrefetchQuery.newBuilder()
                .setUsing(MenuItems.SPARSE_VECTOR)
                .setQuery(nearest(Document.newBuilder()
                        .setText(queryText)
                        .setModel(MenuItems.SPARSE_MODEL)
                        .build()))
                .setLimit(candidates);

        return QueryPoints.newBuilder()
                .setCollectionName(QdrantService.ITEMS_COLLECTION)
                .addPrefetch(dense)
                .addPrefetch(bm25)
                .setQuery(fusion(Fusion.RRF))
                .setWithPayload(WithPayloadSelector.newBuilder().setEnable(true).build())
                .setLimit(limit)
                .build();
    }
}
