package com.anupam.claimsai.ai.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import com.anupam.claimsai.ai.AiException;
import com.anupam.claimsai.config.ClaimsAiProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Exercises the real HTTP client against a local fake of the OpenRouter endpoint. */
class OpenRouterLlmClientTest {

    private static final String OK = "{\"model\":\"%s\",\"choices\":[{\"message\":{\"content\":\"{\\\"a\\\":1}\"}}],"
            + "\"usage\":{\"prompt_tokens\":11,\"completion_tokens\":3}}";

    private static final List<LlmMessage> MESSAGES = List.of(LlmMessage.system("s"),
            LlmMessage.user("hello", List.of("data:image/jpeg;base64,AAAA")));

    private HttpServer server;
    private final List<String> bodies = new CopyOnWriteArrayList<>();
    private final List<String> auth = new CopyOnWriteArrayList<>();
    private final List<String> portkeyApiKeyHeader = new CopyOnWriteArrayList<>();
    private final List<String> portkeyConfigHeader = new CopyOnWriteArrayList<>();

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    /** The responder gets the request body and returns {status, body}. */
    private OpenRouterLlmClient clientWith(Function<String, Object[]> responder, List<String> models,
                                           boolean external, String apiKey) throws IOException {
        return clientWith(responder, models, external, apiKey, null, null, null);
    }

    private OpenRouterLlmClient clientWith(Function<String, Object[]> responder, List<String> models,
                                           boolean external, String apiKey, String gateway, String portkeyApiKey,
                                           String portkeyConfigId) throws IOException {
        return clientWith(responder, models, external, apiKey, gateway, portkeyApiKey, portkeyConfigId, null);
    }

    private OpenRouterLlmClient clientWith(Function<String, Object[]> responder, List<String> models,
                                           boolean external, String apiKey, String gateway, String portkeyApiKey,
                                           String portkeyConfigId, Boolean reasoningEnabled) throws IOException {
        if (server != null) {
            server.stop(0);
        }
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/chat/completions", ex -> {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            bodies.add(body);
            auth.add(ex.getRequestHeaders().getFirst("Authorization"));
            portkeyApiKeyHeader.add(ex.getRequestHeaders().getFirst("x-portkey-api-key"));
            portkeyConfigHeader.add(ex.getRequestHeaders().getFirst("x-portkey-config"));
            Object[] r = responder.apply(body);
            byte[] out = ((String) r[1]).getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders((Integer) r[0], out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        ClaimsAiProperties props = new ClaimsAiProperties(gateway,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1", apiKey, portkeyApiKey,
                portkeyConfigId, models, 2, 5, 3, 1, 0, 0, 0, 0, external, reasoningEnabled);
        return new OpenRouterLlmClient(props);
    }

    @Test
    void successSendsBearerKeyModelAndImageAndReadsUsage() throws IOException {
        OpenRouterLlmClient client = clientWith(b -> new Object[]{200, OK.formatted("m1")}, List.of("m1"), true,
                "k-123");

        LlmResponse r = client.chat(MESSAGES);

        assertThat(r.content()).isEqualTo("{\"a\":1}");
        assertThat(r.promptTokens()).isEqualTo(11);
        assertThat(auth).containsExactly("Bearer k-123");
        assertThat(bodies.get(0)).contains("\"model\":\"m1\"").contains("image_url")
                .contains("data:image/jpeg;base64,AAAA");
        assertThat(bodies.get(0)).doesNotContain("\"reasoning\"");
    }

    @Test
    void retriesTransientErrorsOnSameModel() throws IOException {
        List<Integer> statuses = new ArrayList<>(List.of(503, 429));
        OpenRouterLlmClient client = clientWith(
                b -> statuses.isEmpty() ? new Object[]{200, OK.formatted("m1")}
                        : new Object[]{statuses.remove(0), "{}"},
                List.of("m1"), true, "k");

        assertThat(client.chat(MESSAGES).content()).isNotBlank();
        assertThat(bodies).hasSize(3);
    }

    @Test
    void fallsBackToNextModelWhenFirstKeepsFailing() throws IOException {
        OpenRouterLlmClient client = clientWith(
                b -> b.contains("\"model\":\"bad\"") ? new Object[]{500, "{}"}
                        : new Object[]{200, OK.formatted("good")},
                List.of("bad", "good"), true, "k");

        LlmResponse r = client.chat(MESSAGES);

        assertThat(r.model()).isEqualTo("good");
        assertThat(bodies).hasSize(4);
    }

    @Test
    void clientErrorSkipsRetriesAndFallsBack() throws IOException {
        OpenRouterLlmClient client = clientWith(
                b -> b.contains("\"model\":\"novision\"") ? new Object[]{400, "{}"}
                        : new Object[]{200, OK.formatted("ok")},
                List.of("novision", "ok"), true, "k");

        assertThat(client.chat(MESSAGES).model()).isEqualTo("ok");
        assertThat(bodies).hasSize(2);
    }

    @Test
    void badApiKeyFailsFastWithoutTryingOtherModels() throws IOException {
        OpenRouterLlmClient client = clientWith(b -> new Object[]{401, "{}"}, List.of("a", "b"), true, "k");

        assertThatThrownBy(() -> client.chat(MESSAGES)).isInstanceOf(AiException.class).hasMessageContaining("401");
        assertThat(bodies).hasSize(1);
    }

    @Test
    void allModelsFailingThrowsAiException() throws IOException {
        OpenRouterLlmClient client = clientWith(b -> new Object[]{500, "{}"}, List.of("a", "b"), true, "k");

        assertThatThrownBy(() -> client.chat(MESSAGES)).isInstanceOf(AiException.class);
    }

    @Test
    void emptyReplyIsRetriedThenFails() throws IOException {
        OpenRouterLlmClient client = clientWith(b -> new Object[]{200, "{\"choices\":[]}"}, List.of("a"), true, "k");

        assertThatThrownBy(() -> client.chat(MESSAGES)).isInstanceOf(AiException.class);
        assertThat(bodies).hasSize(3);
    }

    @Test
    void disabledExternalCallsSendNothing() throws IOException {
        OpenRouterLlmClient client = clientWith(b -> new Object[]{200, OK.formatted("m")}, List.of("m"), false, "k");

        assertThatThrownBy(() -> client.chat(MESSAGES)).isInstanceOf(AiException.class)
                .hasMessageContaining("disabled");
        assertThat(bodies).isEmpty();
    }

    @Test
    void missingApiKeyOrModelsSendNothing() throws IOException {
        OpenRouterLlmClient noKey = clientWith(b -> new Object[]{200, OK.formatted("m")}, List.of("m"), true, "");
        assertThatThrownBy(() -> noKey.chat(MESSAGES)).isInstanceOf(AiException.class).hasMessageContaining("API key");

        OpenRouterLlmClient noModels = clientWith(b -> new Object[]{200, OK.formatted("m")}, List.of(), true, "k");
        assertThatThrownBy(() -> noModels.chat(MESSAGES)).isInstanceOf(AiException.class)
                .hasMessageContaining("models");
        assertThat(bodies).isEmpty();
    }

    @Test
    void portkeyGatewaySendsPortkeyHeadersAndModelInsteadOfOpenRouterKey() throws IOException {
        OpenRouterLlmClient client = clientWith(b -> new Object[]{200, OK.formatted("m1")}, List.of("m1"), true,
                null, "portkey", "pk-123", "pc-config-1");

        LlmResponse r = client.chat(MESSAGES);

        assertThat(r.content()).isEqualTo("{\"a\":1}");
        assertThat(auth).containsExactly("Bearer pk-123");
        assertThat(portkeyApiKeyHeader).containsExactly("pk-123");
        assertThat(portkeyConfigHeader).containsExactly("pc-config-1");
    }

    @Test
    void portkeyGatewayMissingApiKeyFailsWithPortkeyMessage() throws IOException {
        OpenRouterLlmClient client = clientWith(b -> new Object[]{200, OK.formatted("m")}, List.of("m"), true, null,
                "portkey", null, null);

        assertThatThrownBy(() -> client.chat(MESSAGES)).isInstanceOf(AiException.class)
                .hasMessageContaining("Portkey").hasMessageContaining("PORTKEY_API_KEY");
    }

    @Test
    void portkeyCanRouteDirectlyWithoutAConfigHeader() throws IOException {
        OpenRouterLlmClient client = clientWith(b -> new Object[]{200, OK.formatted("m1")},
                List.of("@integration/model"), true, null, "portkey", "pk-123", "");

        assertThat(client.chat(MESSAGES).content()).isEqualTo("{\"a\":1}");
        assertThat(portkeyConfigHeader).containsExactly((String) null);
        assertThat(bodies.get(0)).contains("\"model\":\"@integration/model\"");
    }

    @Test
    void reasoningCanBeDisabled() throws IOException {
        OpenRouterLlmClient client = clientWith(b -> new Object[]{200, OK.formatted("m1")},
                List.of("m1"), true, null, "portkey", "pk-123", "", false);

        assertThat(client.chat(MESSAGES).content()).isEqualTo("{\"a\":1}");
        assertThat(bodies.get(0)).contains("\"reasoning\":{\"enabled\":false}");
    }

    @Test
    void tokenExhaustionFailsExplicitlyWithoutRepeatingSameModel() throws IOException {
        String truncated = "{\"choices\":[{\"message\":{\"content\":null},\"finish_reason\":\"length\"}]}";
        OpenRouterLlmClient client = clientWith(b -> new Object[]{200, truncated}, List.of("a"), true, "k");

        assertThatThrownBy(() -> client.chat(MESSAGES)).isInstanceOf(AiException.class)
                .hasMessageContaining("output token limit");
        assertThat(bodies).hasSize(1);
    }

    @Test
    void truncatedContentFallsBackToNextModel() throws IOException {
        String truncated = "{\"choices\":[{\"message\":{\"content\":\"partial\"},\"finish_reason\":\"length\"}]}";
        OpenRouterLlmClient client = clientWith(b -> b.contains("\"model\":\"a\"")
                ? new Object[]{200, truncated} : new Object[]{200, OK.formatted("b")},
                List.of("a", "b"), true, "k");

        assertThat(client.chat(MESSAGES).model()).isEqualTo("b");
        assertThat(bodies).hasSize(2);
    }
}
