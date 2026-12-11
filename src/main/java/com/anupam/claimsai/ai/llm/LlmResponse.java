package com.anupam.claimsai.ai.llm;

import java.util.List;

public record LlmResponse(String content, String model, int promptTokens, int completionTokens,
                          List<ToolCall> toolCalls) {

    public LlmResponse {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public LlmResponse(String content, String model, int promptTokens, int completionTokens) {
        this(content, model, promptTokens, completionTokens, List.of());
    }

    public boolean hasToolCalls() {
        return !toolCalls.isEmpty();
    }
}
