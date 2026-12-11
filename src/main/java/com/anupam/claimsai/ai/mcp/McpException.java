package com.anupam.claimsai.ai.mcp;

/** Failure talking to an MCP server; {@code httpStatus} is 0 when no HTTP response was received. */
public class McpException extends RuntimeException {

    private final int httpStatus;

    public McpException(String message, int httpStatus) {
        super(message);
        this.httpStatus = httpStatus;
    }

    public McpException(String message, Throwable cause) {
        super(message, cause);
        this.httpStatus = 0;
    }

    public int httpStatus() {
        return httpStatus;
    }
}
