package com.incidentcopilot.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ServiceHealthTool implements AgentTool {

    private final ServiceHttpClient client;

    public ServiceHealthTool(ServiceHttpClient client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "get_service_health";
    }

    @Override
    public String description() {
        return "查询指定服务的健康状态、当前故障模式和运行时长。service 只能是 order-service 或 payment-service。";
    }

    @Override
    public Map<String, Object> parameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "service", Map.of(
                                "type", "string",
                                "enum", List.of("order-service", "payment-service"),
                                "description", "服务名"
                        )
                ),
                "required", List.of("service")
        );
    }

    @Override
    public String execute(Map<String, Object> arguments) {
        String service = ToolArgs.string(arguments, "service");
        return client.get(service, "/internal/health");
    }
}
