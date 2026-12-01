package com.incidentcopilot.common;

/**
 * 工具执行结果。失败也必须返回给模型，让模型知道哪条证据链断了。
 */
public record ToolResult(
        String callId,
        String name,
        boolean ok,
        String output,
        String error,
        long durationMs
) {
    public static ToolResult ok(String callId, String name, String output, long durationMs) {
        return new ToolResult(callId, name, true, output, null, durationMs);
    }

    public static ToolResult error(String callId, String name, String error, long durationMs) {
        return new ToolResult(callId, name, false, null, error, durationMs);
    }
}
