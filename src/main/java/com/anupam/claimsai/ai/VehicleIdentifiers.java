package com.anupam.claimsai.ai;

/** Any field may be null when it was not visible in the image. */
public record VehicleIdentifiers(String vin, String plateNumber, Integer odometerKm, double confidence) {

    public static VehicleIdentifiers none() {
        return new VehicleIdentifiers(null, null, null, 0.0);
    }

    public boolean isEmpty() {
        return vin == null && plateNumber == null && odometerKm == null;
    }
}
