package com.anupam.claimsai.mock.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "claims.demo")
public record DemoMockProperties(boolean enabled, String callbackSecret) {

    public DemoMockProperties {
        if (callbackSecret == null || callbackSecret.isBlank()) {
            callbackSecret = "dev-demo-secret";
        }
    }
}
