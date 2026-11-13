package com.anupam.claimsai.ai.llm;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

/** Turns a model reply into a DTO, tolerating markdown fences and prose around the JSON object. */
public final class JsonResponseParser {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private JsonResponseParser() {
    }

    public static <T> T parse(String raw, Class<T> type) {
        String json = extractJson(raw);
        try {
            T value = MAPPER.readValue(json, type);
            if (value == null) {
                throw new InvalidAiResponseException("Reply was empty; a JSON object is required");
            }
            return value;
        } catch (JacksonException e) {
            throw new InvalidAiResponseException("Reply is not valid JSON for the requested schema: "
                    + e.getOriginalMessage(), e);
        }
    }

    static String extractJson(String raw) {
        if (raw == null) {
            throw new InvalidAiResponseException("Reply was empty; a JSON object is required");
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new InvalidAiResponseException("Reply contains no JSON object");
        }
        return raw.substring(start, end + 1);
    }
}
