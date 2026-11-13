package com.anupam.claimsai.document;

public record ExtractedText(String text, Integer pageCount, boolean ocrUsed) {

    public boolean isBlank() {
        return text == null || text.isBlank();
    }
}
