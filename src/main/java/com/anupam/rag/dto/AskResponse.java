package com.anupam.rag.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** Grounded answer. {@code sources} are the retrieved chunks referenced by [n] markers in {@code answer}. */
public record AskResponse(String answer, List<Source> sources, boolean insufficientEvidence) {

    /** {@code documentId} and {@code page} are omitted when unknown; they are never invented. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Source(int citationId, String documentId, String filename, Integer page, String excerpt) {
    }
}
