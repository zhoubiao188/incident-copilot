package com.incidentcopilot.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class MetricsTool implements AgentTool {

    private final ServiceHttpClient client;

    public MetricsTool(ServiceHttpClient client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "query_metrics";
    }

    @Override
    public String description() {
        return "查询服务最近 N 分钟的请求量、P50/P95/P99 延迟、错误率、QPS 和连接池使用情况。";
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
                        "windowMinutes", Map.of(
                                "type", "integer",
                                "minimum", 1,
                                "maximum", 60,
                                "default", 15
                        )
                ),
                "required", List.of("service")
        );
    }

    @Override
    public String execute(Map<String, Object> arguments) {
        String service = ToolArgs.string(arguments, "service");
        int windowMinutes = ToolArgs.integer(arguments, "windowMinutes", 15);
        return client.get(service,
                "/internal/metrics?windowMinutes={windowMinutes}",
                windowMinutes);
    }
}
