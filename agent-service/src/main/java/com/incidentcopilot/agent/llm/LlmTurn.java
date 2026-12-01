package com.incidentcopilot.agent.llm;

import com.incidentcopilot.common.ToolCall;

import java.util.List;

public record LlmTurn(String content, List<ToolCall> toolCalls, String finishReason) {

    public LlmTurn {
        if (toolCalls == null) {
            toolCalls = List.of();
        }
    }

    public boolean hasToolCalls() {
        return !toolCalls.isEmpty();
    }
}
