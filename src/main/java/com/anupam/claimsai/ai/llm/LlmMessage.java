package com.anupam.claimsai.ai.llm;

import java.util.List;

/**
 * One chat message; {@code imageDataUrls} are base64 data URLs for vision calls. Tool turns use
 * {@code toolCalls} (assistant requesting tools) or {@code toolCallId} (role "tool" carrying a result).
 */
public record LlmMessage(String role, String text, List<String> imageDataUrls,
                         List<ToolCall> toolCalls, String toolCallId) {

    public LlmMessage {
        imageDataUrls = imageDataUrls == null ? List.of() : imageDataUrls;
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public LlmMessage(String role, String text, List<String> imageDataUrls) {
        this(role, text, imageDataUrls, List.of(), null);
    }

    public static LlmMessage assistantToolCalls(String text, List<ToolCall> calls) {
        return new LlmMessage("assistant", text, List.of(), calls, null);
    }

    public static LlmMessage toolResult(String toolCallId, String text) {
        return new LlmMessage("tool", text, List.of(), List.of(), toolCallId);
    }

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
