package com.anupam.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.qdrant.client.grpc.Points.Fusion;
import io.qdrant.client.grpc.Points.QueryPoints;
import org.junit.jupiter.api.Test;

class QdrantNativeHybridSearchTest {

    @Test
    void buildsOneQueryWithDensePrefetchAndBm25PrefetchFusedByRrf() {
        QueryPoints query = QdrantNativeHybridSearch.buildQuery("medical payments", 5, 0.4f);

        assertThat(query.getCollectionName()).isEqualTo("policy");
        assertThat(query.getPrefetchCount()).isEqualTo(2);
        assertThat(query.getPrefetch(0).getUsing()).isEmpty();
        assertThat(query.getPrefetch(0).getScoreThreshold()).isEqualTo(0.4f);
        assertThat(query.getPrefetch(0).getLimit()).isEqualTo(15);
        assertThat(query.getPrefetch(1).getUsing()).isEqualTo(MenuItems.SPARSE_VECTOR);
        assertThat(query.getPrefetch(1).hasScoreThreshold()).isFalse();
        assertThat(query.getQuery().getFusion()).isEqualTo(Fusion.RRF);
        assertThat(query.getLimit()).isEqualTo(5);
    }

    @Test
    void omitsDenseThresholdWhenDisabled() {
        QueryPoints query = QdrantNativeHybridSearch.buildQuery("deductible", 3, null);

        assertThat(query.getPrefetch(0).hasScoreThreshold()).isFalse();
    }

    @Test
    void rejectsBlankQueryAndNonPositiveLimit() {
        assertThatThrownBy(() -> QdrantNativeHybridSearch.buildQuery(" ", 5, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QdrantNativeHybridSearch.buildQuery("x", 0, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
