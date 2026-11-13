package com.anupam.claimsai.ai;

public interface DocumentClassifier extends AiComponent {

    DocumentClassification classify(String text);
}
