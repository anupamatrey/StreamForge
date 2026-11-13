package com.anupam.claimsai.ai.llm;

import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.require;
import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.requireConfidence;

import java.util.List;
import java.util.Map;

import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.ai.ShotTypeClassifier;
import com.anupam.claimsai.ai.ShotTypeResult;
import com.anupam.claimsai.config.ClaimsAiProperties;
import com.anupam.claimsai.entity.ShotType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!stub")
public class LlmShotTypeClassifier extends OpenRouterComponent implements ShotTypeClassifier {

    record Payload(ShotType shotType, Double confidence) {
    }

    private final StructuredLlmService llm;

    public LlmShotTypeClassifier(StructuredLlmService llm, ClaimsAiProperties props) {
        super(props);
        this.llm = llm;
    }

    @Override
    public ShotTypeResult classify(AiImage image) {
        Payload p = llm.call("shot-type", PROMPT_VERSION, Map.of(), List.of(image), Payload.class, v -> {
            require(v.shotType() != null, "shot_type must be one of the allowed values");
            requireConfidence(v.confidence(), "confidence");
        });
        return new ShotTypeResult(p.shotType(), p.confidence());
    }
}
