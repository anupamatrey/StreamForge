package com.anupam.claimsai.image;

import java.time.Instant;
import java.util.Map;

public record ExifData(Instant captureTime, Double gpsLat, Double gpsLon, Map<String, Object> exif) {

    public static ExifData empty() {
        return new ExifData(null, null, null, Map.of());
    }
}
