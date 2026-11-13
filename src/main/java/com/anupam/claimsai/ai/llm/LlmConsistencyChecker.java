package com.anupam.claimsai.ai.llm;

import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.require;
import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.requireConfidence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.anupam.claimsai.ai.ConsistencyChecker;
import com.anupam.claimsai.ai.ConsistencyFacts;
import com.anupam.claimsai.ai.ConsistencyFinding;
import com.anupam.claimsai.config.ClaimsAiProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!stub")
public class LlmConsistencyChecker extends OpenRouterComponent implements ConsistencyChecker {

    record Item(String category, String description, Double confidence) {
    }

    record Payload(List<Item> findings) {
    }

    private final StructuredLlmService llm;

    public LlmConsistencyChecker(StructuredLlmService llm, ClaimsAiProperties props) {
        super(props);
        this.llm = llm;
    }

    @Override
    public List<ConsistencyFinding> check(ConsistencyFacts facts) {
        Payload p = llm.call("consistency", PROMPT_VERSION,
                Map.of("loss_description", llm.clip(facts.lossDescription()),
                        "vehicle_summary", llm.clip(facts.vehicleSummary()),
                        "damage_summary", llm.clip(String.join("; ", facts.damageSummary())),
                        "document_fields", llm.clip(String.join("; ", facts.documentFieldsSummary()))),
                List.of(), Payload.class, v -> {
                    require(v.findings() != null, "findings must be an array");
                    for (Item item : v.findings()) {
                        require(item != null && item.category() != null && item.description() != null,
                                "every finding needs a category and description");
                        requireConfidence(item.confidence(), "confidence of finding " + item.category());
                    }
                });
        List<ConsistencyFinding> out = new ArrayList<>();
        for (Item item : p.findings()) {
            out.add(new ConsistencyFinding(item.category(), item.description(), item.confidence()));
        }
        return out;
    }
}
