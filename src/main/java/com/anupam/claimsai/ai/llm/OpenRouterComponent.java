package com.anupam.claimsai.ai.llm;

import com.anupam.claimsai.ai.AiComponent;
import com.anupam.claimsai.config.ClaimsAiProperties;

/** Shared identity for OpenRouter-backed components; the actual model used is recorded after each call. */
abstract class OpenRouterComponent implements AiComponent {

    static final String PROMPT_VERSION = "v1";

    private final ClaimsAiProperties props;

    OpenRouterComponent(ClaimsAiProperties props) {
        this.props = props;
    }

    @Override
    public String provider() {
        return "openrouter";
    }

    @Override
    public String modelName() {
        return props.primaryModel();
    }

    @Override
    public String promptVersion() {
        return PROMPT_VERSION;
    }
}
