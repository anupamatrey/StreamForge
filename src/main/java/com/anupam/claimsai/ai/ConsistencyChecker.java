package com.anupam.claimsai.ai;

import java.util.List;

/** Compares the claim description, AI findings and document fields for contradictions. */
public interface ConsistencyChecker extends AiComponent {

    List<ConsistencyFinding> check(ConsistencyFacts facts);
}
