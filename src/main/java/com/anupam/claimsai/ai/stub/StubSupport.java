package com.anupam.claimsai.ai.stub;

import java.util.Locale;

import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.util.HashUtil;

final class StubSupport {

    static final String PROVIDER = "stub";
    static final String MODEL = "stub-deterministic";

    private StubSupport() {
    }

    /** Deterministic pseudo-random byte derived from the image content. */
    static int hashByte(AiImage image, int index) {
        String hex = HashUtil.sha256Hex(image.content());
        return Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
    }

    /** Lets tests steer stub behaviour through the file name (e.g. "vin.jpg", "lowconf.jpg"). */
    static boolean hint(AiImage image, String keyword) {
        return image.filename() != null && image.filename().toLowerCase(Locale.ROOT).contains(keyword);
    }
}
