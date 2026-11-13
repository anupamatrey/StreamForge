package com.anupam.claimsai.ai.llm;

import java.util.List;

/** One chat message; {@code imageDataUrls} are base64 data URLs for vision calls. */
public record LlmMessage(String role, String text, List<String> imageDataUrls) {

    public static LlmMessage system(String text) {
        return new LlmMessage("system", text, List.of());
    }

    public static LlmMessage user(String text, List<String> imageDataUrls) {
        return new LlmMessage("user", text, imageDataUrls == null ? List.of() : imageDataUrls);
    }

    public static LlmMessage user(String text) {
        return user(text, List.of());
    }

    public static LlmMessage assistant(String text) {
        return new LlmMessage("assistant", text, List.of());
    }
}
