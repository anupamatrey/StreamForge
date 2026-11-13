package com.anupam.claimsai.ai;

/** Non-AI processing step (quality check, hashing) described in the same shape as AI components. */
public record LocalComponent(String name) implements AiComponent {

    @Override
    public String provider() {
        return "local";
    }

    @Override
    public String modelName() {
        return name;
    }

    @Override
    public String promptVersion() {
        return null;
    }
}
