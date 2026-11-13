package com.anupam.claimsai.ai.llm;

import java.util.List;

/** Transport seam: the structured-JSON logic depends on this, so the provider can be swapped or faked. */
public interface LlmClient {

    /** Sends the conversation and returns the raw text reply. Throws {@code AiException} when no model answers. */
    LlmResponse chat(List<LlmMessage> messages);
}
