package com.anupam.claimsai.ai;

import com.anupam.claimsai.entity.DocType;

public record DocumentClassification(DocType docType, double confidence) {
}
