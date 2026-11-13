package com.anupam.claimsai.ai;

public interface ShotTypeClassifier extends AiComponent {

    ShotTypeResult classify(AiImage image);
}
