package com.anupam.claimsai.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "claims.cors")
public record ClaimsCorsProperties(List<String> allowedOrigins) {

    public ClaimsCorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    }
}
