package com.anupam.claimsai.ai.mcp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Minimal MCP client for the Streamable HTTP transport (JSON-RPC over POST to the endpoint).
 *
 * <p>Session flow: {@code initialize} returns an {@code mcp-session-id} header, then
 * {@code notifications/initialized} is sent. The session is cached and re-created once if the
 * server answers 404 (expired or unknown session).
 */
@Component
public class McpToolClient {

    private static final Logger LOG = LoggerFactory.getLogger(McpToolClient.class);
    private static final String PROTOCOL_VERSION = "2024-11-05";
    private static final String SESSION_HEADER = "mcp-session-id";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            // Plain HTTP target: force HTTP/1.1 so no h2c upgrade is attempted.
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    private final URI endpoint;
    private final AtomicLong ids = new AtomicLong(1);
    private final Object sessionLock = new Object();
    private volatile String sessionId;

    public McpToolClient(@Value("${mcp.server.url:http://127.0.0.1:8000/mcp}") String endpointUrl) {
        this.endpoint = URI.create(endpointUrl);
    }

    /** Returns the server's tools, or an empty list if the server is unreachable. */
    public List<McpTool> listTools() {
        try {
            JsonNode result = withSession(sid -> request("tools/list", mapper.createObjectNode(), sid));
            List<McpTool> tools = new ArrayList<>();
            for (JsonNode tool : result.path("tools")) {
                tools.add(new McpTool(
                        tool.path("name").asString(),
                        tool.path("description").asString(""),
                        tool.path("inputSchema")));
            }
            LOG.info("MCP tools discovered: {}", tools.stream().map(McpTool::name).toList());
            return tools;
        } catch (McpException | IOException e) {
            LOG.warn("MCP tool discovery failed at {}: {}", endpoint, e.getMessage());
            return List.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }

    /** Calls a tool and returns its text output. Throws {@link McpException} on failure or tool error. */
    public String callTool(String name, JsonNode arguments) {
        ObjectNode params = mapper.createObjectNode();
        params.put("name", name);
        params.set("arguments", arguments == null ? mapper.createObjectNode() : arguments);
        try {
            JsonNode result = withSession(sid -> request("tools/call", params, sid));
            StringBuilder text = new StringBuilder();
            for (JsonNode part : result.path("content")) {
                if ("text".equals(part.path("type").asString())) {
                    if (!text.isEmpty()) {
                        text.append('\n');
                    }
                    text.append(part.path("text").asString());
                }
            }
            if (result.path("isError").asBoolean(false)) {
                throw new McpException("MCP tool '" + name + "' reported an error: " + text, 0);
            }
            return text.toString();
        } catch (IOException e) {
            throw new McpException("MCP tool '" + name + "' call failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new McpException("MCP tool '" + name + "' call interrupted", e);
        }
    }

    @FunctionalInterface
    private interface SessionCall {
        JsonNode run(String sessionId) throws IOException, InterruptedException;
    }

    private JsonNode withSession(SessionCall call) throws IOException, InterruptedException {
        try {
            return call.run(ensureSession());
        } catch (McpException e) {
            if (e.httpStatus() != 404) {
                throw e;
            }
            LOG.info("MCP session expired; re-initializing.");
            sessionId = null;
            return call.run(ensureSession());
        }
    }

    private String ensureSession() throws IOException, InterruptedException {
        String current = sessionId;
        if (current != null) {
            return current;
        }
        synchronized (sessionLock) {
            if (sessionId == null) {
                sessionId = initializeSession();
            }
            return sessionId;
        }
    }

    private String initializeSession() throws IOException, InterruptedException {
        ObjectNode params = mapper.createObjectNode();
        params.put("protocolVersion", PROTOCOL_VERSION);
        params.set("capabilities", mapper.createObjectNode());
        ObjectNode clientInfo = mapper.createObjectNode();
        clientInfo.put("name", "streamforge");
        clientInfo.put("version", "1.0");
        params.set("clientInfo", clientInfo);

        long id = ids.getAndIncrement();
        HttpResponse<String> response = post(rpcBody("initialize", params, id), null);
        String sid = response.headers().firstValue(SESSION_HEADER).orElseThrow(() ->
                new McpException("MCP initialize returned no " + SESSION_HEADER + " header", response.statusCode()));
        parseResult(response, id);

        // Notification: no id, server answers 202 with no body.
        ObjectNode notification = mapper.createObjectNode();
        notification.put("jsonrpc", "2.0");
        notification.put("method", "notifications/initialized");
        post(notification, sid);

        LOG.info("MCP session initialized at {}", endpoint);
        return sid;
    }

    private JsonNode request(String method, JsonNode params, String sid) throws IOException, InterruptedException {
        long id = ids.getAndIncrement();
        HttpResponse<String> response = post(rpcBody(method, params, id), sid);
        return parseResult(response, id);
    }

    private ObjectNode rpcBody(String method, JsonNode params, long id) {
        ObjectNode body = mapper.createObjectNode();
        body.put("jsonrpc", "2.0");
        body.put("id", id);
        body.put("method", method);
        body.set("params", params);
        return body;
    }

    private HttpResponse<String> post(JsonNode body, String sid) throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .header("MCP-Protocol-Version", PROTOCOL_VERSION)
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
        if (sid != null) {
            builder.header(SESSION_HEADER, sid);
        }
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 300) {
            throw new McpException("MCP HTTP " + response.statusCode() + " from " + endpoint, response.statusCode());
        }
        return response;
    }

    /** Extracts the JSON-RPC result for {@code id}; handles plain JSON and SSE bodies. */
    private JsonNode parseResult(HttpResponse<String> response, long id) {
        String contentType = response.headers().firstValue("Content-Type").orElse("");
        JsonNode message = contentType.startsWith("text/event-stream")
                ? findSseMessage(response.body(), id)
                : parseJson(response.body());
        if (message == null) {
            throw new McpException("MCP response contained no JSON-RPC message for id " + id, response.statusCode());
        }
        if (message.has("error")) {
            throw new McpException("MCP error: " + message.path("error").path("message").asString(), 0);
        }
        return message.path("result");
    }

    private JsonNode findSseMessage(String body, long id) {
        JsonNode fallback = null;
        StringBuilder data = new StringBuilder();
        for (String line : body.split("\n", -1)) {
            String trimmed = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
            if (trimmed.startsWith("data:")) {
                if (!data.isEmpty()) {
                    data.append('\n');
                }
                data.append(trimmed.substring(5).stripLeading());
            } else if (trimmed.isEmpty() && !data.isEmpty()) {
                JsonNode event = parseJson(data.toString());
                data.setLength(0);
                if (event != null) {
                    if (event.path("id").asLong(-1) == id) {
                        return event;
                    }
                    fallback = event;
                }
            }
        }
        if (!data.isEmpty()) {
            JsonNode event = parseJson(data.toString());
            if (event != null && event.path("id").asLong(-1) == id) {
                return event;
            }
            if (event != null) {
                fallback = event;
            }
        }
        return fallback;
    }

    private JsonNode parseJson(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return mapper.readTree(text);
        } catch (Exception e) {
            throw new McpException("MCP returned non-JSON body", e);
        }
    }
}
