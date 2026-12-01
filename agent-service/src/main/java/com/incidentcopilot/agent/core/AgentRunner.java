package com.incidentcopilot.agent.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidentcopilot.agent.config.AgentProperties;
import com.incidentcopilot.agent.llm.LlmClient;
import com.incidentcopilot.agent.llm.LlmMessage;
import com.incidentcopilot.agent.llm.LlmTurn;
import com.incidentcopilot.agent.prompt.SystemPromptSource;
import com.incidentcopilot.agent.tool.ToolRegistry;
import com.incidentcopilot.common.AgentEvent;
import com.incidentcopilot.common.Alert;
import com.incidentcopilot.common.IncidentStatus;
import com.incidentcopilot.common.RemediationProposal;
import com.incidentcopilot.common.ToolCall;
import com.incidentcopilot.common.ToolResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Component
public class AgentRunner {

    private static final Logger log = LoggerFactory.getLogger(AgentRunner.class);

    private final LlmClient llmClient;
    private final ToolRegistry toolRegistry;
    private final ApprovalGate approvalGate;
    private final RemediationExecutor remediationExecutor;
    private final EventSink eventSink;
    private final AgentProperties properties;
    private final SystemPromptSource systemPrompt;
    private final ObjectMapper objectMapper;

    public AgentRunner(LlmClient llmClient,
                       ToolRegistry toolRegistry,
                       ApprovalGate approvalGate,
                       RemediationExecutor remediationExecutor,
                       EventSink eventSink,
                       AgentProperties properties,
                       SystemPromptSource systemPrompt,
                       ObjectMapper objectMapper) {
        this.llmClient = llmClient;
        this.toolRegistry = toolRegistry;
        this.approvalGate = approvalGate;
        this.remediationExecutor = remediationExecutor;
        this.eventSink = eventSink;
        this.properties = properties;
        this.systemPrompt = systemPrompt;
        this.objectMapper = objectMapper;
    }

    public void run(Incident incident) {
        try {
            incident.setStatus(IncidentStatus.INVESTIGATING);
            emit(incident, "run_started", data(
                    "model", llmClient.model(),
                    "maxSteps", properties.maxSteps()
            ));

            List<LlmMessage> messages = new ArrayList<>();
            messages.add(LlmMessage.system(systemPrompt.text()));
            messages.add(LlmMessage.user(buildUserPrompt(incident.getAlert())));

            boolean remediationFailed = false;

            for (int step = 1; step <= properties.maxSteps(); step++) {
                LlmTurn turn = llmClient.next(messages, toolRegistry.specs());

                if (hasText(turn.content())) {
                    emit(incident, "assistant_message", data(
                            "content", turn.content(),
                            "step", step
                    ));
                }

                if (!turn.hasToolCalls()) {
                    String summary = hasText(turn.content()) ? turn.content() : "分析完成";
                    incident.setSummary(summary);
                    incident.setStatus(remediationFailed ? IncidentStatus.FAILED : IncidentStatus.RESOLVED);
                    emit(incident, "run_finished", data(
                            "status", incident.getStatus().name(),
                            "summary", summary,
                            "steps", step
                    ));
                    return;
                }

                messages.add(LlmMessage.assistant(turn.content(), turn.toolCalls()));

                for (ToolCall call : turn.toolCalls()) {
                    emit(incident, "tool_call", toolCallData(call));
                    ToolResult result = toolRegistry.execute(call);
                    emit(incident, "tool_result", toolResultData(result));
                    messages.add(LlmMessage.tool(
                            call.id(),
                            call.name(),
                            result.ok() ? result.output() : "ERROR: " + result.error()
                    ));

                    if ("propose_remediation".equals(call.name()) && result.ok()) {
                        RemediationProposal proposal = readProposal(result.output());
                        incident.setProposal(proposal);

                        CompletableFuture<Boolean> gate = approvalGate.open(incident.getId());
                        incident.setStatus(IncidentStatus.AWAITING_APPROVAL);
                        emit(incident, "proposal", data("proposal", proposal));
                        emit(incident, "awaiting_approval", data(
                                "proposalId", proposal.id(),
                                "timeoutSeconds", properties.approvalTimeout().toSeconds()
                        ));

                        boolean approved = approvalGate.await(gate, properties.approvalTimeout());
                        approvalGate.clear(incident.getId());

                        if (!approved) {
                            String summary = "人工未批准修复建议：" + proposal.action() + " on " + proposal.target();
                            incident.setSummary(summary);
                            incident.setStatus(IncidentStatus.REJECTED);
                            emit(incident, "approval_resolved", data("approved", false));
                            emit(incident, "run_finished", data(
                                    "status", IncidentStatus.REJECTED.name(),
                                    "summary", summary,
                                    "steps", step
                            ));
                            return;
                        }

                        emit(incident, "approval_resolved", data("approved", true));
                        try {
                            String execution = remediationExecutor.execute(proposal);
                            emit(incident, "remediation_executed", data(
                                    "proposalId", proposal.id(),
                                    "result", execution
                            ));
                            messages.add(LlmMessage.user(
                                    "人工已批准并执行修复，执行结果：" + execution
                                            + "。请给出最终结论和后续观察建议。"));
                        } catch (Exception ex) {
                            remediationFailed = true;
                            log.warn("remediation failed for incident {}", incident.getId(), ex);
                            emit(incident, "remediation_failed", data(
                                    "proposalId", proposal.id(),
                                    "error", rootMessage(ex)
                            ));
                            messages.add(LlmMessage.user(
                                    "人工已批准，但修复执行失败：" + rootMessage(ex)
                                            + "。请给出后续处置建议。"));
                        }
                    }
                }
            }

            String summary = "超过最大推理步数 " + properties.maxSteps() + "，Agent 主动停止。";
            incident.setSummary(summary);
            incident.setStatus(IncidentStatus.FAILED);
            emit(incident, "run_finished", data(
                    "status", IncidentStatus.FAILED.name(),
                    "summary", summary,
                    "steps", properties.maxSteps()
            ));
        } catch (Exception e) {
            log.error("agent run failed for incident {}", incident.getId(), e);
            String summary = "Agent 执行失败：" + rootMessage(e);
            incident.setSummary(summary);
            incident.setStatus(IncidentStatus.FAILED);
            emit(incident, "error", data("message", summary));
            emit(incident, "run_finished", data(
                    "status", IncidentStatus.FAILED.name(),
                    "summary", summary
            ));
        }
    }

    private RemediationProposal readProposal(String json) {
        try {
            return objectMapper.readValue(json, RemediationProposal.class);
        } catch (Exception e) {
            throw new IllegalStateException("invalid proposal JSON: " + json, e);
        }
    }

    private Map<String, Object> toolCallData(ToolCall call) {
        return data(
                "callId", call.id(),
                "name", call.name(),
                "arguments", parseArguments(call.arguments())
        );
    }

    private Map<String, Object> toolResultData(ToolResult result) {
        return data(
                "callId", result.callId(),
                "name", result.name(),
                "ok", result.ok(),
                "durationMs", result.durationMs(),
                "output", result.output() == null ? "" : result.output(),
                "error", result.error() == null ? "" : result.error()
        );
    }

    private Object parseArguments(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            return json;
        }
    }

    private void emit(Incident incident, String type, Map<String, Object> data) {
        eventSink.publish(new AgentEvent(
                incident.getId(),
                incident.nextSeq(),
                type,
                Instant.now(),
                data
        ));
    }

    private String buildUserPrompt(Alert alert) {
        return """
                事故告警：
                - 服务：%s
                - 级别：%s
                - 标题：%s
                - 描述：%s
                - 触发时间：%s

                请按“健康状态 -> 指标 -> 日志 -> 最近发布 -> 运行手册 -> 修复建议”的顺序收集证据。
                所有结论必须来自工具返回的数据，不要编造。
                修复建议只能使用 ROLLBACK_DEPLOY 或 RESTART_SERVICE，并且必须调用 propose_remediation。
                """.formatted(
                alert.service(),
                alert.severity(),
                alert.title(),
                alert.description(),
                alert.firedAt()
        );
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static Map<String, Object> data(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return map;
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank() ? current.getClass().getSimpleName() : message;
    }
}
