package com.anupam.claimsai.ai.llm;

import tools.jackson.databind.JsonNode;

/** A function the model may call, in OpenAI function-calling terms. {@code parameters} is a JSON Schema object. */
public record ToolSpec(String name, String description, JsonNode parameters) {
}
