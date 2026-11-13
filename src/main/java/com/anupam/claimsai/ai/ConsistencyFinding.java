package com.anupam.claimsai.ai;

/** One potential inconsistency between the customer's story, the AI findings and the uploaded documents. */
public record ConsistencyFinding(String category, String description, double confidence) {
}
