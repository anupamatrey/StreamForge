package com.anupam.claimsai.ai.stub;

import java.util.List;

import com.anupam.claimsai.ai.ReportFacts;
import com.anupam.claimsai.ai.ReportNarrativeGenerator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Builds a readable narrative by templating the structured facts; no API key required. */
@Component
@Profile("stub")
public class StubReportNarrativeGenerator implements ReportNarrativeGenerator {

    @Override
    public String generate(ReportFacts f) {
        StringBuilder sb = new StringBuilder();
        sb.append("Claim ").append(f.claimNumber()).append(": ");
        sb.append(blankToDefault(f.lossDescription(), "no loss description provided")).append(". ");
        if (f.vehicleSummary() != null && !f.vehicleSummary().isBlank()) {
            sb.append("Vehicle: ").append(f.vehicleSummary()).append(". ");
        }
        sb.append(summarizeList("Damage findings", f.damageSummary(), "no damage findings recorded"));
        sb.append(summarizeList("Fraud signals", f.fraudSignalSummary(), "none detected"));
        sb.append(summarizeList("Consistency issues", f.consistencyIssues(), "none detected"));
        if (f.costRangeSummary() != null && !f.costRangeSummary().isBlank()) {
            sb.append("Estimated repair cost: ").append(f.costRangeSummary()).append(". ");
        }
        if (f.totalLossLikely()) {
            sb.append("Total loss is likely based on damage severity.");
        }
        return sb.toString().strip();
    }

    private static String summarizeList(String label, List<String> items, String emptyText) {
        if (items == null || items.isEmpty()) {
            return label + ": " + emptyText + ". ";
        }
        return label + ": " + String.join("; ", items) + ". ";
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    @Override
    public String provider() {
        return StubSupport.PROVIDER;
    }

    @Override
    public String modelName() {
        return StubSupport.MODEL;
    }

    @Override
    public String promptVersion() {
        return "stub-v1";
    }
}
