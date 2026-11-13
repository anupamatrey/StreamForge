package com.anupam.claimsai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "claims.storage")
public record ClaimsStorageProperties(String rootPath) {

    public ClaimsStorageProperties {
        if (rootPath == null || rootPath.isBlank()) {
            rootPath = "./data/claims-files";
        }
    }
}
