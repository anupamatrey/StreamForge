package com.anupam.claimsai.ai.llm;

/** A tool invocation requested by the model. {@code argumentsJson} is the raw JSON object string from the model. */
public record ToolCall(String id, String name, String argumentsJson) {
}
