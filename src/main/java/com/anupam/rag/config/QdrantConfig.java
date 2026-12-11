package com.anupam.rag.config;

import com.anupam.claimsai.ai.llm.LlmClient;
import com.anupam.rag.QdrantService;
import com.anupam.rag.RagAnswerEngine;
import io.qdrant.client.QdrantClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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
                                    ObjectProvider<LlmClient> llm) {
        return new RagAnswerEngine((query, limit) -> service.retrieve(client, query, limit),
                llm.getIfAvailable());
    }

    @Bean(destroyMethod = "close")
    QdrantClient qdrantClient(QdrantService service,
                              @Value("${qdrant.host}") String host,
                              @Value("${qdrant.port:6334}") int port,
                              @Value("${qdrant.tls:true}") boolean tls) {
        return service.connect(host, port, tls);
    }
}
