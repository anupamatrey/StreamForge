package com.anupam.claimsai.ai;

/** A raw field value as returned by the extractor; normalization and validation happen in code. */
public record FieldResult(String name, String rawValue, double confidence, Integer pageNumber) {
}
