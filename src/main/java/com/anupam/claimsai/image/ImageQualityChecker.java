package com.anupam.claimsai.image;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import com.anupam.claimsai.config.ImageProperties;
import org.springframework.stereotype.Component;

@Component
public class ImageQualityChecker {

    private static final int ANALYSIS_MAX_SIDE = 1024;

    private final ImageProperties props;

    public ImageQualityChecker(ImageProperties props) {
        this.props = props;
    }

    public QualityResult check(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[][] gray = toGray(image);

        double brightness = meanBrightness(gray);
        double laplacianVariance = laplacianVariance(gray);

        List<String> issues = new ArrayList<>();
        if (width < props.minWidth() || height < props.minHeight()) {
            issues.add("low_resolution");
        }
        if (laplacianVariance < props.blurThreshold()) {
            issues.add("blurry");
        }
        if (brightness < props.minBrightness()) {
            issues.add("too_dark");
        }
        if (brightness > props.maxBrightness()) {
            issues.add("too_bright");
        }

        double sharpnessScore = Math.min(1.0, laplacianVariance / (props.blurThreshold() * 2));
        double exposureScore = Math.max(0.0, 1.0 - Math.abs(brightness - 127.5) / 127.5);
        double resolutionScore = Math.min(1.0, ((double) width * height) / (props.minWidth() * props.minHeight() * 2.0));
        double score = Math.round((sharpnessScore + exposureScore + resolutionScore) / 3.0 * 1000.0) / 1000.0;
        return new QualityResult(width, height, laplacianVariance, brightness, score, List.copyOf(issues));
    }

    private static int[][] toGray(BufferedImage src) {
        double scale = Math.min(1.0, (double) ANALYSIS_MAX_SIDE / Math.max(src.getWidth(), src.getHeight()));
        int w = Math.max(1, (int) Math.round(src.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(src.getHeight() * scale));
        BufferedImage gray = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = gray.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        int[][] out = new int[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out[y][x] = gray.getRaster().getSample(x, y, 0);
            }
        }
        return out;
    }

    private static double meanBrightness(int[][] gray) {
        long sum = 0;
        long count = 0;
        for (int[] row : gray) {
            for (int v : row) {
                sum += v;
                count++;
            }
        }
        return count == 0 ? 0 : (double) sum / count;
    }

    /** Variance of the 4-neighbour Laplacian response; low values mean few edges, i.e. blur. */
    private static double laplacianVariance(int[][] gray) {
        int h = gray.length;
        int w = gray[0].length;
        if (h < 3 || w < 3) {
            return 0;
        }
        double sum = 0;
        double sumSq = 0;
        long n = 0;
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                double lap = gray[y - 1][x] + gray[y + 1][x] + gray[y][x - 1] + gray[y][x + 1] - 4.0 * gray[y][x];
                sum += lap;
                sumSq += lap * lap;
                n++;
            }
        }
        double mean = sum / n;
        return sumSq / n - mean * mean;
    }
}
