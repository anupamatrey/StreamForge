package com.anupam.claimsai.ai;

import com.anupam.claimsai.entity.ShotType;

public interface VehicleIdentifierReader extends AiComponent {

    VehicleIdentifiers read(AiImage image, ShotType shotType);
}
