package com.anupam.claimsai.ai.llm;

public record LlmResponse(String content, String model, int promptTokens, int completionTokens) {
}
