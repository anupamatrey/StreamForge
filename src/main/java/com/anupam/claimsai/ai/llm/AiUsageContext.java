package com.anupam.claimsai.ai.llm;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Collects token usage and actual model per worker thread so {@code AiCallRecorder} can store it on the
 * processing_run row. Pipeline steps run synchronously on one worker thread, so a ThreadLocal is sufficient.
 */
public final class AiUsageContext {

    private static final ThreadLocal<Usage> CURRENT = new ThreadLocal<>();

    private AiUsageContext() {
    }

    public static void reset() {
        CURRENT.remove();
    }

    public static void add(LlmResponse response) {
        Usage usage = CURRENT.get();
        if (usage == null) {
            usage = new Usage();
            CURRENT.set(usage);
        }
        usage.calls++;
        usage.promptTokens += response.promptTokens();
        usage.completionTokens += response.completionTokens();
        if (response.model() != null && !response.model().isBlank()) {
            usage.model = response.model();
        }
    }

    public static Usage drain() {
        Usage usage = CURRENT.get();
        CURRENT.remove();
        return usage;
    }

    public static final class Usage {
        private int calls;
        private int promptTokens;
        private int completionTokens;
        private String model;

        public String model() {
            return model;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("calls", calls);
            map.put("prompt_tokens", promptTokens);
            map.put("completion_tokens", completionTokens);
            return map;
        }
    }
}
