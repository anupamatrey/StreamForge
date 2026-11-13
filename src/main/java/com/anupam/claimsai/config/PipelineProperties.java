package com.anupam.claimsai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "claims.pipeline")
public record PipelineProperties(int corePoolSize, int maxPoolSize, int queueCapacity) {

    public PipelineProperties {
        corePoolSize = corePoolSize <= 0 ? 2 : corePoolSize;
        maxPoolSize = Math.max(maxPoolSize <= 0 ? 4 : maxPoolSize, corePoolSize);
        queueCapacity = queueCapacity <= 0 ? 100 : queueCapacity;
    }
}
