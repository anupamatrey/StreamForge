package com.anupam.claimsai.ai.llm;

import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.require;

import java.util.Map;

import com.anupam.claimsai.ai.ReportFacts;
import com.anupam.claimsai.ai.ReportNarrativeGenerator;
import com.anupam.claimsai.config.ClaimsAiProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!stub")
public class LlmReportNarrativeGenerator extends OpenRouterComponent implements ReportNarrativeGenerator {

    record Payload(String narrative) {
    }

    private final StructuredLlmService llm;

    public LlmReportNarrativeGenerator(StructuredLlmService llm, ClaimsAiProperties props) {
        super(props);
        this.llm = llm;
    }

    @Override
    public String generate(ReportFacts f) {
        Payload p = llm.call("narrative", PROMPT_VERSION,
                Map.of("claim_number", f.claimNumber(),
                        "loss_description", llm.clip(f.lossDescription()),
                        "vehicle_summary", llm.clip(f.vehicleSummary()),
                        "damage_summary", llm.clip(String.join("; ", f.damageSummary())),
                        "fraud_signals", llm.clip(String.join("; ", f.fraudSignalSummary())),
                        "consistency_issues", llm.clip(String.join("; ", f.consistencyIssues())),
                        "cost_range", f.costRangeSummary() == null ? "unknown" : f.costRangeSummary(),
                        "total_loss_likely", String.valueOf(f.totalLossLikely())),
                java.util.List.of(), Payload.class,
                v -> require(v.narrative() != null && !v.narrative().isBlank(), "narrative must not be blank"));
        return p.narrative();
    }
}
