package com.anupam.claimsai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tess4J OCR settings. OCR is only attempted when a PDF has no text layer and {@code tessdataPath}
 * points at a folder containing the traineddata files (needs the Tesseract native library).
 */
@ConfigurationProperties(prefix = "claims.document")
public record DocumentProperties(String tessdataPath, String ocrLanguage, int ocrMaxPages, int ocrDpi,
                                 int minTextLength, double lowConfidenceThreshold) {

    public DocumentProperties {
        ocrLanguage = ocrLanguage == null || ocrLanguage.isBlank() ? "eng" : ocrLanguage;
        ocrMaxPages = ocrMaxPages <= 0 ? 10 : ocrMaxPages;
        ocrDpi = ocrDpi <= 0 ? 200 : ocrDpi;
        minTextLength = minTextLength <= 0 ? 20 : minTextLength;
        lowConfidenceThreshold = lowConfidenceThreshold <= 0 ? 0.7 : lowConfidenceThreshold;
    }

    public boolean ocrConfigured() {
        return tessdataPath != null && !tessdataPath.isBlank();
    }
}
