package com.anupam.claimsai.ai;

/** Identity of an AI (or local) component, recorded on every processing_run row. */
public interface AiComponent {

    String provider();

    String modelName();

    String promptVersion();
}
