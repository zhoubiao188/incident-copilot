package com.incidentcopilot.common;

/**
 * LLM 发起的一次工具调用。arguments 保留原始 JSON 字符串，避免在协议层丢失结构。
 */
public record ToolCall(String id, String name, String arguments) {
}
