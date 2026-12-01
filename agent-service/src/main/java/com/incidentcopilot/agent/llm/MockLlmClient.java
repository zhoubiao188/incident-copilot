package com.incidentcopilot.agent.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidentcopilot.common.ToolCall;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 一个确定性的“假模型”，让整个仓库不配 API Key 也能完整跑通。
 * 它按固定顺序产出工具调用，模拟一次真实的排障过程。
 * 生产环境把 app.llm.mock 设为 false 即可切换到 OpenAI 兼容模型。
 */
@Component
@ConditionalOnProperty(name = "app.llm.mock", havingValue = "true", matchIfMissing = true)
public class MockLlmClient implements LlmClient {

    private final ObjectMapper objectMapper;
    private final AtomicInteger callSequence = new AtomicInteger();

    public MockLlmClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public LlmTurn next(List<LlmMessage> messages, List<ToolSpec> tools) {
        long toolResults = messages.stream()
                .filter(message -> "tool".equals(message.role()))
                .count();

        return switch ((int) toolResults) {
            case 0 -> call("get_service_health", Map.of("service", "order-service"));
            case 1 -> call("query_metrics", Map.of(
                    "service", "order-service",
                    "windowMinutes", 15
            ));
            case 2 -> call("query_metrics", Map.of(
                    "service", "payment-service",
                    "windowMinutes", 15
            ));
            case 3 -> call("search_logs", Map.of(
                    "service", "order-service",
                    "keyword", "timeout",
                    "limit", 20
            ));
            case 4 -> call("recent_deploys", Map.of(
                    "service", "payment-service",
                    "limit", 3
            ));
            case 5 -> call("search_runbooks", Map.of(
                    "query", "payment timeout connection pool rollback"
            ));
            case 6 -> call("propose_remediation", Map.of(
                    "action", "ROLLBACK_DEPLOY",
                    "target", "payment-service",
                    "rationale", "payment-service v2.3.1 发布后 P99 从约 120ms 升至约 1500ms，"
                            + "order-service 日志出现大量 Read timed out；时间线与发布记录吻合，"
                            + "回滚到 v2.3.0 可恢复支付超时配置。",
                    "risk", "LOW",
                    "params", Map.of("version", "v2.3.0")
            ));
            default -> new LlmTurn("""
                    根因定位：payment-service 在 25 分钟前发布的 v2.3.1 将支付网关 readTimeout 从 800ms 调整为 1500ms，\
                    导致 order-service 的 800ms 读超时被稳定触发，订单接口 P99 升至约 1.2s 且 5xx 升高。\
                    修复建议已执行：回滚 payment-service 到 v2.3.0。\
                    建议继续观察 10 分钟支付 P99、order-service 5xx 比例和连接池 pending 数，确认恢复后再关闭事故。
                    """, List.of(), "stop");
        };
    }

    private LlmTurn call(String name, Map<String, Object> arguments) {
        try {
            String json = objectMapper.writeValueAsString(arguments);
            return new LlmTurn(null,
                    List.of(new ToolCall("mock-call-" + callSequence.incrementAndGet(), name, json)),
                    "tool_calls");
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("failed to serialize mock tool arguments", e);
        }
    }

    @Override
    public String model() {
        return "mock-incident-llm";
    }
}
