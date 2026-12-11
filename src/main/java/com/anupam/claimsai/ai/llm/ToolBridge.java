package com.anupam.claimsai.ai.llm;

import java.util.List;

/** Executes model-requested tools and exposes their specs. Implementations own discovery and safety checks. */
public interface ToolBridge {

    ToolBridge NONE = new ToolBridge() {
        @Override
        public List<ToolSpec> tools() {
            return List.of();
        }

        @Override
        public String execute(String name, String argumentsJson) {
            return "Unknown tool: " + name;
        }
    };

    /** Tools currently available; empty when none are reachable. */
    List<ToolSpec> tools();

    /** Runs a tool and returns text the model can read. Failures should be returned as text, not thrown. */
    String execute(String name, String argumentsJson);
}
