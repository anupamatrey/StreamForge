package com.anupam.claimsai.ai.stub;

import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.ai.VehicleIdentifierReader;
import com.anupam.claimsai.ai.VehicleIdentifiers;
import com.anupam.claimsai.entity.ShotType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("stub")
public class StubVehicleIdentifierReader implements VehicleIdentifierReader {

    public static final String VALID_VIN = "1M8GDM9AXKP042788";
    public static final String INVALID_VIN = "1M8GDM9AXKP042789";

    @Override
    public VehicleIdentifiers read(AiImage image, ShotType shotType) {
        return switch (shotType) {
            case VIN -> new VehicleIdentifiers(StubSupport.hint(image, "badvin") ? INVALID_VIN : VALID_VIN,
                    null, null, 0.9);
            case PLATE -> new VehicleIdentifiers(null, "ABC1234", null, 0.9);
            case ODOMETER -> new VehicleIdentifiers(null, null, 45213, 0.9);
            default -> VehicleIdentifiers.none();
        };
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
