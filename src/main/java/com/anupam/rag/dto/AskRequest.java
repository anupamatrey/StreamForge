package com.anupam.rag.dto;

/** Question for POST /api/ask. {@code limit} defaults to 5 and is bounded to 1-10 when omitted or out of range. */
public record AskRequest(String question, Integer limit) {
}
