package com.anupam.claimsai.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Random;

import com.anupam.claimsai.config.ImageProperties;
import org.junit.jupiter.api.Test;

public class ImageQualityCheckerTest {

    private final ImageQualityChecker checker = new ImageQualityChecker(new ImageProperties(0, 0, 0, 0, 0, 0));
    private final PerceptualHasher hasher = new PerceptualHasher();

    public static BufferedImage noise(int w, int h, long seed) {
        Random random = new Random(seed);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = 60 + random.nextInt(140);
                img.setRGB(x, y, new Color(v, v, v).getRGB());
            }
        }
        return img;
    }

    public static BufferedImage solid(int w, int h, Color color) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return img;
    }

    @Test
    void sharpWellExposedImageIsUsable() {
        QualityResult r = checker.check(noise(800, 600, 1));

        assertTrue(r.usable(), r.issues().toString());
        assertEquals(800, r.width());
        assertTrue(r.qualityScore() > 0.5);
    }

    @Test
    void flatImageIsBlurry() {
        QualityResult r = checker.check(solid(800, 600, new Color(128, 128, 128)));

        assertTrue(r.issues().contains("blurry"));
        assertFalse(r.usable());
    }

    @Test
    void darkAndBrightImagesAreFlagged() {
        assertTrue(checker.check(solid(800, 600, new Color(5, 5, 5))).issues().contains("too_dark"));
        assertTrue(checker.check(solid(800, 600, new Color(250, 250, 250))).issues().contains("too_bright"));
    }

    @Test
    void smallImageIsLowResolution() {
        assertTrue(checker.check(noise(200, 150, 2)).issues().contains("low_resolution"));
    }

    @Test
    void dHashIsStableAndDistinguishesImages() {
        BufferedImage a = noise(800, 600, 1);
        String hashA = hasher.dHash(a);

        assertEquals(16, hashA.length());
        assertEquals(hashA, hasher.dHash(a));
        assertEquals(0, PerceptualHasher.hammingDistance(hashA, hashA));
        assertTrue(PerceptualHasher.hammingDistance(hashA, hasher.dHash(gradient())) > 0);
    }

    private static BufferedImage gradient() {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 600; y++) {
            for (int x = 0; x < 800; x++) {
                int v = 255 - x * 255 / 799;
                img.setRGB(x, y, new Color(v, v, v).getRGB());
            }
        }
        return img;
    }
}
