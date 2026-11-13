package com.anupam.claimsai.ai;

/** Turns structured claim facts into an adjuster-readable narrative summary. Never invents repair costs. */
public interface ReportNarrativeGenerator extends AiComponent {

    String generate(ReportFacts facts);
}
