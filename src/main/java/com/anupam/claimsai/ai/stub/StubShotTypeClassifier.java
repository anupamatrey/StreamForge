package com.anupam.claimsai.ai.stub;

import java.util.List;

import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.ai.ShotTypeClassifier;
import com.anupam.claimsai.ai.ShotTypeResult;
import com.anupam.claimsai.entity.ShotType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("stub")
public class StubShotTypeClassifier implements ShotTypeClassifier {

    private static final List<ShotType> EXTERIOR = List.of(ShotType.FRONT, ShotType.REAR, ShotType.LEFT,
            ShotType.RIGHT, ShotType.FRONT_LEFT, ShotType.FRONT_RIGHT, ShotType.REAR_LEFT, ShotType.REAR_RIGHT,
            ShotType.CLOSEUP_DAMAGE);

    @Override
    public ShotTypeResult classify(AiImage image) {
        if (StubSupport.hint(image, "vin")) {
            return new ShotTypeResult(ShotType.VIN, 0.95);
        }
        if (StubSupport.hint(image, "odometer")) {
            return new ShotTypeResult(ShotType.ODOMETER, 0.95);
        }
        if (StubSupport.hint(image, "plate")) {
            return new ShotTypeResult(ShotType.PLATE, 0.95);
        }
        if (StubSupport.hint(image, "interior")) {
            return new ShotTypeResult(ShotType.INTERIOR, 0.9);
        }
        return new ShotTypeResult(EXTERIOR.get(StubSupport.hashByte(image, 0) % EXTERIOR.size()), 0.9);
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
