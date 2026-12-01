package com.incidentcopilot.agent.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Component
public class DeployHistoryTool implements AgentTool {

    private final ObjectMapper objectMapper;
    private final List<Deploy> deploys;

    public DeployHistoryTool(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        Instant now = Instant.now();
        this.deploys = List.of(
                new Deploy("payment-service", "v2.3.1", "a1b2c3d", "li.wei",
                        now.minus(25, ChronoUnit.MINUTES),
                        "重构支付网关连接池配置，readTimeout 从 800ms 调整为 1500ms"),
                new Deploy("payment-service", "v2.3.0", "9f8e7d6", "li.wei",
                        now.minus(3, ChronoUnit.DAYS),
                        "支持退款幂等"),
                new Deploy("order-service", "v1.8.2", "c3d4e5f", "wang.fang",
                        now.minus(2, ChronoUnit.DAYS),
                        "订单查询增加本地缓存"),
                new Deploy("order-service", "v1.8.1", "7a8b9c0", "wang.fang",
                        now.minus(9, ChronoUnit.DAYS),
                        "修复库存扣减重复提交")
        );
    }

    @Override
    public String name() {
        return "recent_deploys";
    }

    @Override
    public String description() {
        return "查询服务最近的发布记录，包括版本、提交、发布人和变更说明。故障时间线常与发布相关。";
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
                        "limit", Map.of(
                                "type", "integer",
                                "minimum", 1,
                                "maximum", 10,
                                "default", 3
                        )
                ),
                "required", List.of("service")
        );
    }

    @Override
    public String execute(Map<String, Object> arguments) throws Exception {
        String service = ToolArgs.string(arguments, "service");
        int limit = ToolArgs.integer(arguments, "limit", 3);

        List<Deploy> result = deploys.stream()
                .filter(deploy -> deploy.service().equals(service))
                .sorted(Comparator.comparing(Deploy::deployedAt).reversed())
                .limit(limit)
                .toList();
        return objectMapper.writeValueAsString(result);
    }

    public record Deploy(
            String service,
            String version,
            String commit,
            String author,
            Instant deployedAt,
            String change
    ) {
    }
}
