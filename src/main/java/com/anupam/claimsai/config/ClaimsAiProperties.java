package com.anupam.claimsai.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * OpenAI-compatible chat settings. Two gateways are supported, selected by {@code gateway}
 * ({@code openrouter}, the default, or {@code portkey}): OpenRouter is called directly with a bearer API key;
 * Portkey is called as a proxy in front of a configured provider, authenticated with its own API key and an
 * optional config id. All keys must come from the environment, never from source.
 */
@ConfigurationProperties(prefix = "claims.ai")
public record ClaimsAiProperties(String gateway, String baseUrl, String apiKey, String portkeyApiKey,
                                 String portkeyConfigId, List<String> models, int connectTimeoutSeconds,
                                 int requestTimeoutSeconds, int maxAttempts, long backoffMillis, int maxTokens,
                                 double temperature, int maxInputChars, int maxImageDimension,
                                 Boolean externalEnabled, Boolean reasoningEnabled) {

    public ClaimsAiProperties {
        gateway = gateway == null || gateway.isBlank() ? "openrouter" : gateway.trim().toLowerCase();
        boolean portkey = "portkey".equals(gateway);
        baseUrl = baseUrl == null || baseUrl.isBlank()
                ? (portkey ? "https://api.portkey.ai/v1" : "https://openrouter.ai/api/v1")
                : baseUrl;
        models = models == null ? List.of() : models.stream().filter(m -> m != null && !m.isBlank()).toList();
        connectTimeoutSeconds = connectTimeoutSeconds <= 0 ? 10 : connectTimeoutSeconds;
        requestTimeoutSeconds = requestTimeoutSeconds <= 0 ? 60 : requestTimeoutSeconds;
        maxAttempts = maxAttempts <= 0 ? 3 : maxAttempts;
        backoffMillis = backoffMillis <= 0 ? 1000 : backoffMillis;
        maxTokens = maxTokens <= 0 ? 2000 : maxTokens;
        maxInputChars = maxInputChars <= 0 ? 30000 : maxInputChars;
        maxImageDimension = maxImageDimension <= 0 ? 1600 : maxImageDimension;
        externalEnabled = externalEnabled == null || externalEnabled;
    }

    public boolean isPortkey() {
        return "portkey".equals(gateway);
    }

    public boolean hasApiKey() {
        return isPortkey() ? portkeyApiKey != null && !portkeyApiKey.isBlank()
                : apiKey != null && !apiKey.isBlank();
    }

    /** First configured model, used to label processing_run rows before a call is made. */
    public String primaryModel() {
        return models.isEmpty() ? "unconfigured" : models.get(0);
    }
}
