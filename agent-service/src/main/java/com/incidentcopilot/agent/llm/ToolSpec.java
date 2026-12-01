package com.incidentcopilot.agent.llm;

import java.util.Map;

public record ToolSpec(String name, String description, Map<String, Object> parameters) {
}
