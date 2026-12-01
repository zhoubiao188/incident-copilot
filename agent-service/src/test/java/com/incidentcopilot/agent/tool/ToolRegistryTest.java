package com.incidentcopilot.agent.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidentcopilot.common.ToolCall;
import com.incidentcopilot.common.ToolResult;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ToolRegistryTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void executesRegisteredTool() {
        ToolRegistry registry = registry(tool("echo", args -> "hello " + args.get("name")));

        ToolResult result = registry.execute(new ToolCall("1", "echo", "{\"name\":\"agent\"}"));

        assertThat(result.ok()).isTrue();
        assertThat(result.output()).isEqualTo("hello agent");
        assertThat(result.durationMs()).isGreaterThanOrEqualTo(0);
    }

    @Test
    void rejectsUnknownTool() {
        ToolRegistry registry = registry(tool("echo", args -> "ok"));

        ToolResult result = registry.execute(new ToolCall("1", "drop_database", "{}"));

        assertThat(result.ok()).isFalse();
        assertThat(result.error()).contains("unknown tool");
    }

    @Test
    void rejectsInvalidArgumentsJson() {
        ToolRegistry registry = registry(tool("echo", args -> "ok"));

        ToolResult result = registry.execute(new ToolCall("1", "echo", "not-json"));

        assertThat(result.ok()).isFalse();
        assertThat(result.error()).contains("invalid arguments JSON");
    }

    @Test
    void enforcesHardTimeout() {
        ToolRegistry registry = new ToolRegistry(
                List.of(tool("slow", args -> {
                    Thread.sleep(500);
                    return "done";
                })),
                objectMapper,
                Duration.ofMillis(50),
                1000
        );

        ToolResult result = registry.execute(new ToolCall("1", "slow", "{}"));

        assertThat(result.ok()).isFalse();
        assertThat(result.error()).contains("tool timeout");
    }

    @Test
    void truncatesLargeOutput() {
        ToolRegistry registry = new ToolRegistry(
                List.of(tool("big", args -> "x".repeat(100))),
                objectMapper,
                Duration.ofSeconds(1),
                10
        );

        ToolResult result = registry.execute(new ToolCall("1", "big", "{}"));

        assertThat(result.ok()).isTrue();
        assertThat(result.output()).hasSize(10 + "...[truncated]".length());
        assertThat(result.output()).endsWith("...[truncated]");
    }

    @Test
    void rejectsDuplicateToolNames() {
        assertThatThrownBy(() -> new ToolRegistry(
                List.of(tool("echo", args -> "a"), tool("echo", args -> "b")),
                objectMapper,
                Duration.ofSeconds(1),
                1000
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicate tool name");
    }

    private ToolRegistry registry(AgentTool tool) {
        return new ToolRegistry(List.of(tool), objectMapper, Duration.ofSeconds(1), 1000);
    }

    private static AgentTool tool(String name, ThrowingFunction<Map<String, Object>, String> function) {
        return new AgentTool() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public String description() {
                return "test tool";
            }

            @Override
            public Map<String, Object> parameters() {
                return Map.of("type", "object");
            }

            @Override
            public String execute(Map<String, Object> arguments) throws Exception {
                return function.apply(arguments);
            }
        };
    }

    @FunctionalInterface
    private interface ThrowingFunction<T, R> {
        R apply(T value) throws Exception;
    }
}
