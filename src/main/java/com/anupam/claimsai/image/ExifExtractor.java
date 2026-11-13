package com.anupam.claimsai.image;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TimeZone;

import com.drew.imaging.ImageMetadataReader;
import com.drew.lang.GeoLocation;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifSubIFDDirectory;
import com.drew.metadata.exif.GpsDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ExifExtractor {

    private static final Logger log = LoggerFactory.getLogger(ExifExtractor.class);

    /** Never throws: images without (or with corrupt) EXIF simply yield empty data. */
    public ExifData extract(byte[] imageBytes) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(imageBytes));
            Map<String, Object> exif = new LinkedHashMap<>();

            ExifIFD0Directory ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (ifd0 != null) {
                put(exif, "make", ifd0.getString(ExifIFD0Directory.TAG_MAKE));
                put(exif, "model", ifd0.getString(ExifIFD0Directory.TAG_MODEL));
                put(exif, "software", ifd0.getString(ExifIFD0Directory.TAG_SOFTWARE));
            }

            Instant captureTime = null;
            ExifSubIFDDirectory sub = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class);
            if (sub != null) {
                Date original = sub.getDateOriginal(TimeZone.getTimeZone("UTC"));
                if (original != null) {
                    captureTime = original.toInstant();
                    exif.put("dateTimeOriginal", captureTime.toString());
                }
            }

            Double lat = null;
            Double lon = null;
            GpsDirectory gps = metadata.getFirstDirectoryOfType(GpsDirectory.class);
            if (gps != null) {
                GeoLocation location = gps.getGeoLocation();
                if (location != null && !location.isZero()) {
                    lat = location.getLatitude();
                    lon = location.getLongitude();
                }
            }
            return new ExifData(captureTime, lat, lon, exif);
        } catch (Exception e) {
            log.debug("No readable EXIF metadata ({})", e.getClass().getSimpleName());
            return ExifData.empty();
        }
    }

    private static void put(Map<String, Object> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value.trim());
        }
    }
}
