package com.anupam.claimsai.image;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import org.springframework.stereotype.Component;

/** Difference hash (dHash): 64 bits comparing adjacent pixels of a 9x8 grayscale thumbnail. */
@Component
public class PerceptualHasher {

    public String dHash(BufferedImage image) {
        BufferedImage small = new BufferedImage(9, 8, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image, 0, 0, 9, 8, null);
        g.dispose();

        long bits = 0;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                bits <<= 1;
                if (small.getRaster().getSample(x, y, 0) > small.getRaster().getSample(x + 1, y, 0)) {
                    bits |= 1;
                }
            }
        }
        return String.format("%016x", bits);
    }

    public static int hammingDistance(String hashA, String hashB) {
        return Long.bitCount(Long.parseUnsignedLong(hashA, 16) ^ Long.parseUnsignedLong(hashB, 16));
    }
}
