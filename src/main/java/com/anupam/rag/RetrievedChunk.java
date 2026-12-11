package com.anupam.rag;

/** A stored document chunk returned by retrieval. {@code documentId} and {@code page} are null when not stored. */
public record RetrievedChunk(String documentId, String filename, Integer page, String text, double score) {
}
