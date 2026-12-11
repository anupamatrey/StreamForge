package com.anupam.claimsai.ai.llm;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.anupam.claimsai.ai.AiException;
import com.anupam.claimsai.config.ClaimsAiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * OpenAI-compatible chat client. Supports two gateways via {@link ClaimsAiProperties#gateway()}: calling
 * OpenRouter directly with a bearer API key, or routing through Portkey (which adds its own auth headers and
 * proxies to whatever provider its config/integration points at). Tries each configured model in order; per
 * model it retries transient failures (429, 5xx, timeouts) with exponential backoff. Request and response
 * bodies are never logged.
 */
@Component
@Profile("!stub")
public class OpenRouterLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenRouterLlmClient.class);

    private final ClaimsAiProperties props;
    private final HttpClient http;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public OpenRouterLlmClient(ClaimsAiProperties props) {
        this.props = props;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(props.connectTimeoutSeconds()))
                .build();
    }

    @Override
    public LlmResponse chat(List<LlmMessage> messages) {
        return chat(messages, List.of());
    }

    @Override
    public LlmResponse chat(List<LlmMessage> messages, List<ToolSpec> tools, ToolChoice toolChoice) {
        if (!props.externalEnabled()) {
            throw new AiException("Sending data to external AI providers is disabled (claims.ai.external-enabled)");
        }
        if (!props.hasApiKey()) {
            throw new AiException(props.isPortkey()
                    ? "Portkey API key is not configured (PORTKEY_API_KEY)"
                    : "OpenRouter API key is not configured (OPENROUTER_API_KEY)");
        }
        if (props.models().isEmpty()) {
            throw new AiException("No OpenRouter models configured (claims.ai.models)");
        }
        AiException last = null;
        for (String model : props.models()) {
            try {
                return callWithRetries(model, messages, tools, toolChoice);
            } catch (FatalAiException e) {
                throw e;
            } catch (AiException e) {
                last = e;
                log.warn("Model {} failed ({}); trying next model if available", model, e.getMessage());
            }
        }
        throw new AiException("All configured models failed: " + last.getMessage());
    }

    private LlmResponse callWithRetries(String model, List<LlmMessage> messages, List<ToolSpec> tools,
                                        ToolChoice toolChoice) {
        AiException last = null;
        for (int attempt = 0; attempt < props.maxAttempts(); attempt++) {
            if (attempt > 0) {
                sleep(props.backoffMillis() * (1L << (attempt - 1)));
            }
            try {
                return callOnce(model, messages, tools, toolChoice);
            } catch (RetryableAiException e) {
                last = e;
            }
        }
        throw last == null ? new AiException("Model call failed") : last;
    }

    private LlmResponse callOnce(String model, List<LlmMessage> messages, List<ToolSpec> tools,
                                 ToolChoice toolChoice) {
        HttpRequest.Builder builder = HttpRequest
                .newBuilder(URI.create(props.baseUrl().replaceAll("/+$", "") + "/chat/completions"))
                .timeout(Duration.ofSeconds(props.requestTimeoutSeconds()))
                .header("Content-Type", "application/json");
        if (props.isPortkey()) {
            builder.header("Authorization", "Bearer " + props.portkeyApiKey())
                    .header("x-portkey-api-key", props.portkeyApiKey());
            if (props.portkeyConfigId() != null && !props.portkeyConfigId().isBlank()) {
                builder.header("x-portkey-config", props.portkeyConfigId());
            }
        } else {
            builder.header("Authorization", "Bearer " + props.apiKey());
        }
        HttpRequest request = builder.POST(HttpRequest.BodyPublishers.ofString(body(model, messages, tools, toolChoice))).build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new RetryableAiException("I/O error calling model: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FatalAiException("Interrupted while calling model");
        }
        int status = response.statusCode();
        if (status == 401 || status == 403) {
            throw new FatalAiException("Gateway rejected the API key (HTTP " + status + ")");
        }
        if (status == 408 || status == 429 || status >= 500) {
            throw new RetryableAiException("Transient HTTP " + status);
        }
        if (status >= 400) {
            throw new AiException("Model rejected the request (HTTP " + status + ")");
        }
        return parse(response.body());
    }

    private String body(String model, List<LlmMessage> messages, List<ToolSpec> tools, ToolChoice toolChoice) {
        List<Map<String, Object>> wire = new ArrayList<>();
        for (LlmMessage m : messages) {
            if ("tool".equals(m.role())) {
                wire.add(Map.of("role", "tool", "tool_call_id", m.toolCallId(), "content", m.text()));
                continue;
            }
            if (!m.toolCalls().isEmpty()) {
                List<Map<String, Object>> calls = new ArrayList<>();
                for (ToolCall c : m.toolCalls()) {
                    calls.add(Map.of("id", c.id(), "type", "function",
                            "function", Map.of("name", c.name(), "arguments", c.argumentsJson())));
                }
                Map<String, Object> turn = new LinkedHashMap<>();
                turn.put("role", "assistant");
                turn.put("content", m.text() == null ? "" : m.text());
                turn.put("tool_calls", calls);
                wire.add(turn);
                continue;
            }
            if (m.imageDataUrls().isEmpty()) {
                wire.add(Map.of("role", m.role(), "content", m.text()));
                continue;
            }
            List<Map<String, Object>> parts = new ArrayList<>();
            parts.add(Map.of("type", "text", "text", m.text()));
            for (String url : m.imageDataUrls()) {
                parts.add(Map.of("type", "image_url", "image_url", Map.of("url", url)));
            }
            wire.add(Map.of("role", m.role(), "content", parts));
        }
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", model);
        request.put("messages", wire);
        request.put("max_tokens", props.maxTokens());
        request.put("temperature", props.temperature());
        if (tools.isEmpty()) {
            request.put("response_format", Map.of("type", "json_object"));
        } else {
            List<Map<String, Object>> wireTools = new ArrayList<>();
            for (ToolSpec t : tools) {
                wireTools.add(Map.of("type", "function",
                        "function", Map.of("name", t.name(), "description", t.description(),
                                "parameters", mapper.convertValue(t.parameters(), Map.class))));
            }
            request.put("tools", wireTools);
            request.put("tool_choice", toolChoice.wire());
        }
        if (props.reasoningEnabled() != null) {
            request.put("reasoning", Map.of("enabled", props.reasoningEnabled()));
        }
        return mapper.writeValueAsString(request);
    }

    private LlmResponse parse(String json) {
        JsonNode root;
        try {
            root = mapper.readTree(json);
        } catch (JacksonException e) {
            throw new RetryableAiException("Model returned an unreadable response");
        }
        JsonNode choice = root.path("choices").path(0);
        if ("length".equals(choice.path("finish_reason").asString())) {
            throw new AiException("Model response exceeded the output token limit; adjust max-tokens or reasoning");
        }
        JsonNode message = choice.path("message");
        JsonNode usage = root.path("usage");
        String model = root.path("model").asString("");
        int promptTokens = usage.path("prompt_tokens").asInt(0);
        int completionTokens = usage.path("completion_tokens").asInt(0);

        List<ToolCall> toolCalls = new ArrayList<>();
        for (JsonNode call : message.path("tool_calls")) {
            JsonNode fn = call.path("function");
            String name = fn.path("name").asString("");
            if (name.isBlank()) {
                continue;
            }
            String args = fn.path("arguments").isString() ? fn.path("arguments").asString() : "{}";
            toolCalls.add(new ToolCall(call.path("id").asString(""), name, args.isBlank() ? "{}" : args));
        }
        if (!toolCalls.isEmpty()) {
            String text = message.path("content").isString() ? message.path("content").asString() : "";
            return new LlmResponse(text, model, promptTokens, completionTokens, toolCalls);
        }

        JsonNode content = message.path("content");
        if (!content.isString() || content.asString().isBlank()) {
            throw new RetryableAiException("Model returned an empty reply");
        }
        return new LlmResponse(content.asString(), model, promptTokens, completionTokens);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FatalAiException("Interrupted during backoff");
        }
    }

    /** Worth retrying on the same model. */
    static class RetryableAiException extends AiException {
        RetryableAiException(String message) {
            super(message);
        }
    }

    /** Retrying or switching model cannot help (bad key, interruption). */
    static class FatalAiException extends AiException {
        FatalAiException(String message) {
            super(message);
        }
    }
}
