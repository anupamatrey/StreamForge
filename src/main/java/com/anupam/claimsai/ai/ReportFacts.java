package com.anupam.claimsai.ai;

import java.util.List;

/** Structured facts summarized for {@link ReportNarrativeGenerator}; the LLM never invents cost figures. */
public record ReportFacts(String claimNumber, String lossDescription, String vehicleSummary,
                          List<String> damageSummary, List<String> fraudSignalSummary,
                          List<String> consistencyIssues, String costRangeSummary, boolean totalLossLikely) {
}
