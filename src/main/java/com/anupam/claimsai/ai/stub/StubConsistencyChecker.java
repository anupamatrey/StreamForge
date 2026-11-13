package com.anupam.claimsai.ai.stub;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.anupam.claimsai.ai.ConsistencyChecker;
import com.anupam.claimsai.ai.ConsistencyFacts;
import com.anupam.claimsai.ai.ConsistencyFinding;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Deterministic heuristic checks so the finalization stage runs without any API key:
 * (1) the loss description talks about damage/collision but no damage findings exist,
 * (2) a VIN mentioned in a document does not match the vehicle record's VIN.
 */
@Component
@Profile("stub")
public class StubConsistencyChecker implements ConsistencyChecker {

    private static final List<String> DAMAGE_WORDS = List.of("damage", "collision", "crash", "accident", "hit");

    @Override
    public List<ConsistencyFinding> check(ConsistencyFacts facts) {
        List<ConsistencyFinding> findings = new ArrayList<>();
        String description = facts.lossDescription() == null ? "" : facts.lossDescription().toLowerCase(Locale.ROOT);
        boolean mentionsDamage = DAMAGE_WORDS.stream().anyMatch(description::contains);
        if (mentionsDamage && (facts.damageSummary() == null || facts.damageSummary().isEmpty())) {
            findings.add(new ConsistencyFinding("STORY_MISMATCH",
                    "Loss description mentions vehicle damage, but no damage findings were recorded from the photos",
                    0.6));
        }

        String vehicleVin = extractVin(facts.vehicleSummary());
        if (vehicleVin != null && facts.documentFieldsSummary() != null) {
            for (String line : facts.documentFieldsSummary()) {
                String documentVin = extractVin(line);
                if (documentVin != null && !documentVin.equalsIgnoreCase(vehicleVin)) {
                    findings.add(new ConsistencyFinding("VIN_MISMATCH",
                            "Document VIN " + documentVin + " does not match the vehicle record VIN " + vehicleVin,
                            0.7));
                }
            }
        }
        return findings;
    }

    private static String extractVin(String text) {
        if (text == null) {
            return null;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b[A-HJ-NPR-Z0-9]{17}\\b",
                java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
        return m.find() ? m.group() : null;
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
