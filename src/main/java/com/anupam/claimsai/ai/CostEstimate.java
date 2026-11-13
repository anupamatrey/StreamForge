package com.anupam.claimsai.ai;

import java.math.BigDecimal;

/** Repair cost range from a fixed table. Costs are never produced by an LLM. */
public record CostEstimate(BigDecimal low, BigDecimal high, String currency) {
}
