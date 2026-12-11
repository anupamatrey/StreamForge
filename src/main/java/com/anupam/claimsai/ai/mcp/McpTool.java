package com.anupam.claimsai.ai.mcp;

import tools.jackson.databind.JsonNode;

/** A tool advertised by an MCP server via {@code tools/list}. */
public record McpTool(String name, String description, JsonNode inputSchema) {
}
