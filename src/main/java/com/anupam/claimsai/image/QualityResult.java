package com.anupam.claimsai.image;

import java.util.List;

public record QualityResult(int width, int height, double blurScore, double brightness, double qualityScore,
                            List<String> issues) {

    public boolean usable() {
        return issues.isEmpty();
    }
}
