package com.incidentcopilot.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class LogSearchTool implements AgentTool {

    private final ServiceHttpClient client;

    public LogSearchTool(ServiceHttpClient client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "search_logs";
    }

    @Override
    public String description() {
        return "按关键字检索服务最近日志，返回时间、级别和消息，用于定位异常堆栈、超时和连接池错误。";
    }

    @Override
    public Map<String, Object> parameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "service", Map.of(
                                "type", "string",
                                "enum", List.of("order-service", "payment-service")
                        ),
                        "keyword", Map.of(
                                "type", "string",
                                "description", "检索关键字，例如 timeout、connection、5xx"
                        ),
                        "limit", Map.of(
                                "type", "integer",
                                "minimum", 1,
                                "maximum", 100,
                                "default", 50
                        )
                ),
                "required", List.of("service")
        );
    }

    @Override
    public String execute(Map<String, Object> arguments) {
        String service = ToolArgs.string(arguments, "service");
        String keyword = ToolArgs.string(arguments, "keyword", "");
        int limit = ToolArgs.integer(arguments, "limit", 50);
        return client.get(service,
                "/internal/logs?keyword={keyword}&limit={limit}",
                keyword,
                limit);
    }
}
