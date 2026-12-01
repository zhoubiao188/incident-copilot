package com.incidentcopilot.agent.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidentcopilot.agent.config.AgentProperties;
import com.incidentcopilot.agent.llm.LlmClient;
import com.incidentcopilot.agent.llm.LlmMessage;
import com.incidentcopilot.agent.llm.LlmTurn;
import com.incidentcopilot.agent.llm.ToolSpec;
import com.incidentcopilot.agent.tool.AgentTool;
import com.incidentcopilot.agent.tool.ProposeRemediationTool;
import com.incidentcopilot.agent.tool.ToolRegistry;
import com.incidentcopilot.common.AgentEvent;
import com.incidentcopilot.common.Alert;
import com.incidentcopilot.common.IncidentStatus;
import com.incidentcopilot.common.ToolCall;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class AgentRunnerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void runsToolsWaitsForApprovalAndExecutesRemediation() {
        AtomicInteger llmCalls = new AtomicInteger();
        LlmClient llmClient = new LlmClient() {
            @Override
            public LlmTurn next(List<LlmMessage> messages, List<ToolSpec> tools) {
                int call = llmCalls.incrementAndGet();
                if (call == 1) {
                    return new LlmTurn(null, List.of(new ToolCall(
                            "call-1", "echo", "{\"text\":\"metrics-ok\"}")), "tool_calls");
                }
                if (call == 2) {
                    return new LlmTurn(null, List.of(new ToolCall(
                            "call-2",
                            "propose_remediation",
                            """
                                    {"action":"ROLLBACK_DEPLOY","target":"payment-service",\
                                    "rationale":"payment deploy correlates with latency spike",\
                                    "risk":"LOW","params":{"version":"v2.3.0"}}
                                    """
                    )), "tool_calls");
                }
                return new LlmTurn("根因是 payment-service v2.3.1，已回滚到 v2.3.0。", List.of(), "stop");
            }

            @Override
            public String model() {
                return "test-llm";
            }
        };

        ToolRegistry registry = new ToolRegistry(
                List.of(
                        tool("echo", args -> "metrics-ok"),
                        new ProposeRemediationTool(objectMapper)
                ),
                objectMapper,
                Duration.ofSeconds(1),
                4000
        );

        ApprovalGate gate = new ApprovalGate();
        CopyOnWriteArrayList<AgentEvent> events = new CopyOnWriteArrayList<>();
        EventSink sink = event -> {
            events.add(event);
            if ("awaiting_approval".equals(event.type())) {
                CompletableFuture.runAsync(() -> gate.resolve(event.incidentId(), true));
            }
        };

        AtomicInteger executions = new AtomicInteger();
        RemediationExecutor executor = proposal -> {
            executions.incrementAndGet();
            return "{\"status\":\"rolled_back\",\"version\":\"v2.3.0\"}";
        };

        AgentProperties properties = new AgentProperties(
                8, Duration.ofSeconds(1), 4000, Duration.ofSeconds(2));
        AgentRunner runner = new AgentRunner(
                llmClient, registry, gate, executor, sink, properties, () -> "system", objectMapper);

        Incident incident = new Incident("incident-1", new Alert(
                "alert-1", "order-service", "P1", "订单接口 P99 升高", "test", Instant.now()));

        runner.run(incident);

        assertThat(incident.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(incident.getSummary()).contains("已回滚");
        assertThat(executions).hasValue(1);
        assertThat(events).extracting(AgentEvent::type).contains(
                "run_started",
                "tool_call",
                "tool_result",
                "proposal",
                "awaiting_approval",
                "approval_resolved",
                "remediation_executed",
                "run_finished"
        );
    }

    @Test
    void stopsWhenHumanRejectsTheProposal() {
        LlmClient llmClient = new LlmClient() {
            @Override
            public LlmTurn next(List<LlmMessage> messages, List<ToolSpec> tools) {
                return new LlmTurn(null, List.of(new ToolCall(
                        "call-1",
                        "propose_remediation",
                        """
                                {"action":"RESTART_SERVICE","target":"order-service",\
                                "rationale":"service looks stuck according to health check",\
                                "risk":"MEDIUM"}
                                """
                )), "tool_calls");
            }

            @Override
            public String model() {
                return "test-llm";
            }
        };

        ToolRegistry registry = new ToolRegistry(
                List.of(new ProposeRemediationTool(objectMapper)),
                objectMapper,
                Duration.ofSeconds(1),
                4000
        );

        ApprovalGate gate = new ApprovalGate();
        EventSink sink = event -> {
            if ("awaiting_approval".equals(event.type())) {
                CompletableFuture.runAsync(() -> gate.resolve(event.incidentId(), false));
            }
        };

        AtomicInteger executions = new AtomicInteger();
        RemediationExecutor executor = proposal -> {
            executions.incrementAndGet();
            return "should-not-run";
        };

        AgentRunner runner = new AgentRunner(
                llmClient,
                registry,
                gate,
                executor,
                sink,
                new AgentProperties(8, Duration.ofSeconds(1), 4000, Duration.ofSeconds(2)),
                () -> "system",
                objectMapper
        );

        Incident incident = new Incident("incident-2", new Alert(
                "alert-2", "order-service", "P1", "订单接口 P99 升高", "test", Instant.now()));

        runner.run(incident);

        assertThat(incident.getStatus()).isEqualTo(IncidentStatus.REJECTED);
        assertThat(incident.getSummary()).contains("未批准");
        assertThat(executions).hasValue(0);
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
