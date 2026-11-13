package com.anupam.claimsai.ai.llm;

import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.require;
import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.requireConfidence;

import java.util.List;
import java.util.Map;

import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.ai.VehicleIdentifierReader;
import com.anupam.claimsai.ai.VehicleIdentifiers;
import com.anupam.claimsai.config.ClaimsAiProperties;
import com.anupam.claimsai.entity.ShotType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!stub")
public class LlmVehicleIdentifierReader extends OpenRouterComponent implements VehicleIdentifierReader {

    record Payload(String vin, String plateNumber, Integer odometerKm, Double confidence) {
    }

    private final StructuredLlmService llm;

    public LlmVehicleIdentifierReader(StructuredLlmService llm, ClaimsAiProperties props) {
        super(props);
        this.llm = llm;
    }

    @Override
    public VehicleIdentifiers read(AiImage image, ShotType shotType) {
        Payload p = llm.call("vehicle-identifiers", PROMPT_VERSION, Map.of("shot_type", shotType.name()),
                List.of(image), Payload.class, v -> {
                    requireConfidence(v.confidence(), "confidence");
                    require(v.odometerKm() == null || v.odometerKm() >= 0, "odometer_km must not be negative");
                });
        return new VehicleIdentifiers(clean(p.vin(), true), clean(p.plateNumber(), true), p.odometerKm(),
                p.confidence());
    }

    private static String clean(String value, boolean upper) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("null")) {
            return null;
        }
        String s = value.strip();
        return upper ? s.toUpperCase(java.util.Locale.ROOT) : s;
    }
}
