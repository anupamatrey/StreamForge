package com.anupam.rag.config;

import com.anupam.claimsai.ai.llm.LlmClient;
import com.anupam.claimsai.ai.llm.ToolBridge;
import com.anupam.rag.QdrantService;
import com.anupam.rag.RagAnswerEngine;
import io.qdrant.client.QdrantClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Locale;

@Configuration
public class QdrantConfig {
    @Bean
    QdrantService qdrantService(@Value("${qdrant.dense-score-threshold:0.4}") float denseScoreThreshold) {
        QdrantService service = new QdrantService();
        service.setDenseScoreThreshold(denseScoreThreshold > 0 ? denseScoreThreshold : null);
        return service;
    }

    @Bean
    RagAnswerEngine ragAnswerEngine(QdrantService service,
                                    QdrantClient client,
                                    ObjectProvider<LlmClient> llm,
                                    ObjectProvider<ToolBridge> tools,
                                    @Value("${qdrant.hybrid-mode:client}") String hybridMode) {
        return new RagAnswerEngine(retriever(service, client, hybridMode), llm.getIfAvailable(),
                tools.getIfAvailable(() -> ToolBridge.NONE));
    }

    /**
     * "client": dense and BM25 run as two requests, fused in the app. "native": one Qdrant query with prefetch and
     * server-side RRF.
     */
    static RagAnswerEngine.Retriever retriever(QdrantService service, QdrantClient client, String hybridMode) {
        return switch (hybridMode.trim().toLowerCase(Locale.ROOT)) {
            case "client" -> (query, limit) -> service.retrieve(client, query, limit);
            case "native" -> (query, limit) -> service.retrieveNative(client, query, limit);
            default -> throw new IllegalStateException(
                    "qdrant.hybrid-mode must be 'client' or 'native', but was '" + hybridMode + "'");
        };
    }

    @Bean(destroyMethod = "close")
    QdrantClient qdrantClient(QdrantService service,
                              @Value("${qdrant.host}") String host,
                              @Value("${qdrant.port:6334}") int port,
                              @Value("${qdrant.tls:true}") boolean tls) {
        return service.connect(host, port, tls);
    }
}
