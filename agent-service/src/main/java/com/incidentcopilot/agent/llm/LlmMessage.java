package com.incidentcopilot.agent.llm;

import com.incidentcopilot.common.ToolCall;

import java.util.List;

/**
 * 与 OpenAI Chat Completions 对齐的最小消息模型。
 */
public record LlmMessage(
        String role,
        String content,
        String toolCallId,
        String name,
        List<ToolCall> toolCalls
) {
    public LlmMessage {
        if (toolCalls == null) {
            toolCalls = List.of();
        }
    }

    public static LlmMessage system(String content) {
        return new LlmMessage("system", content, null, null, List.of());
    }

    public static LlmMessage user(String content) {
        return new LlmMessage("user", content, null, null, List.of());
    }

    public static LlmMessage assistant(String content, List<ToolCall> toolCalls) {
        return new LlmMessage("assistant", content, null, null, toolCalls);
    }

    public static LlmMessage tool(String toolCallId, String name, String content) {
        return new LlmMessage("tool", content, toolCallId, name, List.of());
    }
}
