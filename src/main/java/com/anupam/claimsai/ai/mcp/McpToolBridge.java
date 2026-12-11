package com.anupam.claimsai.ai.mcp;

import com.anupam.claimsai.ai.llm.ToolBridge;
import com.anupam.claimsai.ai.llm.ToolSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Set;

/**
 * Exposes an allow-listed subset of the MCP server's tools to the LLM. Discovery is retried until it succeeds,
 * so a server that starts after the app does not require a restart.
 */
@Component
public class McpToolBridge implements ToolBridge {

    private static final Logger log = LoggerFactory.getLogger(McpToolBridge.class);
    static final Set<String> ALLOWED_TOOLS = Set.of("get_state_deductible");

    private final McpToolClient client;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private volatile List<ToolSpec> cached = List.of();

    public McpToolBridge(McpToolClient client) {
        this.client = client;
    }

    @Override
    public List<ToolSpec> tools() {
        if (cached.isEmpty()) {
            List<ToolSpec> discovered = client.listTools().stream()
                    .filter(t -> ALLOWED_TOOLS.contains(t.name()))
                    .map(t -> new ToolSpec(t.name(),
                            t.description() == null ? "" : t.description(),
                            t.inputSchema() == null ? mapper.createObjectNode().put("type", "object") : t.inputSchema()))
                    .toList();
            if (!discovered.isEmpty()) {
                cached = discovered;
            }
        }
        return cached;
    }

    @Override
    public String execute(String name, String argumentsJson) {
        if (!ALLOWED_TOOLS.contains(name)) {
            return "Error: tool '" + name + "' is not available";
        }
        try {
            JsonNode args = mapper.readTree(argumentsJson == null || argumentsJson.isBlank() ? "{}" : argumentsJson);
            return client.callTool(name, args);
        } catch (JacksonException e) {
            return "Error: tool arguments were not valid JSON";
        } catch (McpException e) {
            log.warn("MCP tool {} failed: {}", name, e.getMessage());
            return "Error: tool call failed";
        }
    }
}
