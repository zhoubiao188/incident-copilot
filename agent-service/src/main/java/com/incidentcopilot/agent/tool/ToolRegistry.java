package com.incidentcopilot.agent.tool;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidentcopilot.agent.llm.ToolSpec;
import com.incidentcopilot.common.ToolCall;
import com.incidentcopilot.common.ToolResult;
import jakarta.annotation.PreDestroy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 工具注册表：模型只能调用注册过的工具，并且每个调用都有硬超时、错误隔离和输出截断。
 */
public class ToolRegistry {

    private final Map<String, AgentTool> tools;
    private final ObjectMapper objectMapper;
    private final Duration timeout;
    private final int maxOutputChars;
    private final ExecutorService executor;
    private final boolean ownsExecutor;

    public ToolRegistry(List<AgentTool> tools,
                        ObjectMapper objectMapper,
                        Duration timeout,
                        int maxOutputChars) {
        this(tools, objectMapper, timeout, maxOutputChars,
                Executors.newCachedThreadPool(runnable -> {
                    Thread thread = new Thread(runnable, "tool-call");
                    thread.setDaemon(true);
                    return thread;
                }), true);
    }

    ToolRegistry(List<AgentTool> tools,
                 ObjectMapper objectMapper,
                 Duration timeout,
                 int maxOutputChars,
                 ExecutorService executor,
                 boolean ownsExecutor) {
        this.objectMapper = objectMapper;
        this.timeout = timeout;
        this.maxOutputChars = maxOutputChars;
        this.executor = executor;
        this.ownsExecutor = ownsExecutor;

        Map<String, AgentTool> registered = new TreeMap<>();
        for (AgentTool tool : tools) {
            if (registered.putIfAbsent(tool.name(), tool) != null) {
                throw new IllegalArgumentException("duplicate tool name: " + tool.name());
            }
        }
        this.tools = Map.copyOf(registered);
    }

    public List<ToolSpec> specs() {
        return tools.values().stream()
                .map(tool -> new ToolSpec(tool.name(), tool.description(), tool.parameters()))
                .toList();
    }

    public ToolResult execute(ToolCall call) {
        long start = System.nanoTime();
        AgentTool tool = tools.get(call.name());
        if (tool == null) {
            return ToolResult.error(call.id(), call.name(),
                    "unknown tool: " + call.name(), elapsedMs(start));
        }

        Map<String, Object> arguments;
        try {
            arguments = objectMapper.readValue(
                    call.arguments(),
                    new TypeReference<Map<String, Object>>() {
                    }
            );
        } catch (Exception e) {
            return ToolResult.error(call.id(), call.name(),
                    "invalid arguments JSON: " + e.getMessage(), elapsedMs(start));
        }

        Future<String> future = executor.submit(() -> tool.execute(arguments));
        try {
            String output = future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (output == null) {
                output = "";
            }
            if (output.length() > maxOutputChars) {
                output = output.substring(0, maxOutputChars) + "...[truncated]";
            }
            return ToolResult.ok(call.id(), call.name(), output, elapsedMs(start));
        } catch (TimeoutException e) {
            future.cancel(true);
            return ToolResult.error(call.id(), call.name(),
                    "tool timeout after " + timeout.toMillis() + "ms", elapsedMs(start));
        } catch (ExecutionException e) {
            return ToolResult.error(call.id(), call.name(),
                    rootMessage(e.getCause()), elapsedMs(start));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ToolResult.error(call.id(), call.name(),
                    "tool call interrupted", elapsedMs(start));
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank() ? current.getClass().getSimpleName() : message;
    }

    @PreDestroy
    public void close() {
        if (ownsExecutor) {
            executor.shutdownNow();
        }
    }
}
