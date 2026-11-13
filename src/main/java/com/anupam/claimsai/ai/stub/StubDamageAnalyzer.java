package com.anupam.claimsai.ai.stub;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.ai.DamageAnalyzer;
import com.anupam.claimsai.ai.DamageFindingResult;
import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.Severity;
import com.anupam.claimsai.entity.ShotType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("stub")
public class StubDamageAnalyzer implements DamageAnalyzer {

    private static final List<String[]> PARTS = List.of(
            new String[]{"front_bumper", "front"}, new String[]{"hood", "front"},
            new String[]{"left_door", "left"}, new String[]{"right_door", "right"},
            new String[]{"rear_bumper", "rear"}, new String[]{"trunk", "rear"},
            new String[]{"left_fender", "left"}, new String[]{"right_fender", "right"});

    private static final List<DamageType> TYPES = List.of(DamageType.DENT, DamageType.SCRATCH, DamageType.CRACK,
            DamageType.PAINT_DAMAGE);

    private static final List<Severity> SEVERITIES = List.of(Severity.MINOR, Severity.MODERATE, Severity.SEVERE);

    @Override
    public List<DamageFindingResult> analyze(AiImage image, ShotType shotType) {
        if (StubSupport.hint(image, "nodamage")) {
            return List.of();
        }
        int count = 1 + (StubSupport.hashByte(image, 1) % 2);
        double confidence = StubSupport.hint(image, "lowconf") ? 0.45 : 0.85;
        boolean preExisting = StubSupport.hint(image, "preexisting");
        List<DamageFindingResult> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String[] part = PARTS.get((StubSupport.hashByte(image, 2) + i) % PARTS.size());
            out.add(new DamageFindingResult(part[0], part[1],
                    TYPES.get((StubSupport.hashByte(image, 3) + i) % TYPES.size()),
                    SEVERITIES.get((StubSupport.hashByte(image, 4) + i) % SEVERITIES.size()),
                    confidence,
                    Map.of("x", 0.2 + 0.1 * i, "y", 0.3, "w", 0.3, "h", 0.2),
                    "Stub-detected damage on " + part[0],
                    preExisting));
        }
        return out;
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
