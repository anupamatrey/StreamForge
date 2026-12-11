package com.anupam.claimsai.ai.llm;

import java.util.List;

/** Transport seam: the structured-JSON logic depends on this, so the provider can be swapped or faked. */
public interface LlmClient {

    /** Sends the conversation and returns the raw text reply. Throws {@code AiException} when no model answers. */
    LlmResponse chat(List<LlmMessage> messages);

    /** Sends the conversation with tools the model may call. Clients without tool support reject a non-empty list. */
    default LlmResponse chat(List<LlmMessage> messages, List<ToolSpec> tools) {
        return chat(messages, tools, ToolChoice.AUTO);
    }

    /** Like {@link #chat(List, List)}; {@link ToolChoice#REQUIRED} forces the model to call one of the tools. */
    default LlmResponse chat(List<LlmMessage> messages, List<ToolSpec> tools, ToolChoice toolChoice) {
        if (tools != null && !tools.isEmpty()) {
            throw new UnsupportedOperationException("This LLM client does not support tool calling");
        }
        return chat(messages);
    }

    enum ToolChoice {
        AUTO, REQUIRED;

        String wire() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
