package com.anupam.claimsai.ai.llm;

import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.require;
import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.requireConfidence;

import java.util.List;
import java.util.Map;

import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.ai.DamageAnalyzer;
import com.anupam.claimsai.ai.DamageFindingResult;
import com.anupam.claimsai.config.ClaimsAiProperties;
import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.Severity;
import com.anupam.claimsai.entity.ShotType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!stub")
public class LlmDamageAnalyzer extends OpenRouterComponent implements DamageAnalyzer {

    private static final int MAX_FINDINGS = 20;

    record Finding(String part, String zone, DamageType damageType, Severity severity, Double confidence,
                   Map<String, Double> bbox, String description, Boolean preExistingSuspected) {
    }

    record Payload(List<Finding> findings) {
    }

    private final StructuredLlmService llm;

    public LlmDamageAnalyzer(StructuredLlmService llm, ClaimsAiProperties props) {
        super(props);
        this.llm = llm;
    }

    @Override
    public List<DamageFindingResult> analyze(AiImage image, ShotType shotType) {
        Payload p = llm.call("damage", PROMPT_VERSION, Map.of("shot_type", shotType.name()), List.of(image),
                Payload.class, LlmDamageAnalyzer::validate);
        return p.findings().stream().limit(MAX_FINDINGS).map(LlmDamageAnalyzer::toResult).toList();
    }

    private static void validate(Payload p) {
        require(p.findings() != null, "findings must be an array (empty when no damage is visible)");
        for (Finding f : p.findings()) {
            require(f != null && f.part() != null && !f.part().isBlank(), "every finding needs a part");
            require(f.damageType() != null, "damage_type must be one of the allowed values");
            require(f.severity() != null, "severity must be one of the allowed values");
            requireConfidence(f.confidence(), "confidence");
            if (f.bbox() != null) {
                for (String key : List.of("x", "y", "w", "h")) {
                    Double v = f.bbox().get(key);
                    require(v != null && v >= 0.0 && v <= 1.0, "bbox." + key + " must be a number between 0 and 1");
                }
            }
        }
    }

    private static DamageFindingResult toResult(Finding f) {
        Map<String, Object> bbox = f.bbox() == null ? null : Map.of("x", f.bbox().get("x"), "y", f.bbox().get("y"),
                "w", f.bbox().get("w"), "h", f.bbox().get("h"));
        return new DamageFindingResult(f.part().strip().toLowerCase(java.util.Locale.ROOT), f.zone(),
                f.damageType(), f.severity(), f.confidence(), bbox, f.description(),
                Boolean.TRUE.equals(f.preExistingSuspected()));
    }
}
