package com.anupam.claimsai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Image quality thresholds. Laplacian variance is measured on a grayscale copy capped at 1024px. */
@ConfigurationProperties(prefix = "claims.image")
public record ImageProperties(int minWidth, int minHeight, double blurThreshold, double minBrightness,
                              double maxBrightness, double lowConfidenceThreshold) {

    public ImageProperties {
        minWidth = minWidth <= 0 ? 640 : minWidth;
        minHeight = minHeight <= 0 ? 480 : minHeight;
        blurThreshold = blurThreshold <= 0 ? 100.0 : blurThreshold;
        minBrightness = minBrightness <= 0 ? 40.0 : minBrightness;
        maxBrightness = maxBrightness <= 0 ? 215.0 : maxBrightness;
        lowConfidenceThreshold = lowConfidenceThreshold <= 0 ? 0.6 : lowConfidenceThreshold;
    }
}
