package com.incidentcopilot.agent.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidentcopilot.common.RemediationProposal;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 只生成建议，不执行。执行发生在人工审批通过之后，由 HttpRemediationExecutor 完成。
 */
@Component
public class ProposeRemediationTool implements AgentTool {

    private static final Set<String> ALLOWED_ACTIONS = Set.of("ROLLBACK_DEPLOY", "RESTART_SERVICE");
    private static final Set<String> ALLOWED_TARGETS = Set.of("order-service", "payment-service");
    private static final Set<String> ALLOWED_RISKS = Set.of("LOW", "MEDIUM", "HIGH");

    private final ObjectMapper objectMapper;

    public ProposeRemediationTool(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "propose_remediation";
    }

    @Override
    public String description() {
        return "提交修复建议，等待人工审批后才会执行。action 只能是 ROLLBACK_DEPLOY 或 RESTART_SERVICE。";
    }

    @Override
    public Map<String, Object> parameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "action", Map.of(
                                "type", "string",
                                "enum", List.of("ROLLBACK_DEPLOY", "RESTART_SERVICE")
                        ),
                        "target", Map.of(
                                "type", "string",
                                "enum", List.of("order-service", "payment-service")
                        ),
                        "rationale", Map.of(
                                "type", "string",
                                "description", "基于工具证据的根因判断和修复理由"
                        ),
                        "risk", Map.of(
                                "type", "string",
                                "enum", List.of("LOW", "MEDIUM", "HIGH")
                        ),
                        "params", Map.of(
                                "type", "object",
                                "description", "动作参数，例如回滚目标版本"
                        )
                ),
                "required", List.of("action", "target", "rationale", "risk")
        );
    }

    @Override
    public String execute(Map<String, Object> arguments) throws Exception {
        String action = ToolArgs.string(arguments, "action").toUpperCase();
        String target = ToolArgs.string(arguments, "target");
        String rationale = ToolArgs.string(arguments, "rationale");
        String risk = ToolArgs.string(arguments, "risk", "MEDIUM").toUpperCase();

        if (!ALLOWED_ACTIONS.contains(action)) {
            throw new IllegalArgumentException("action is not allowed: " + action);
        }
        if (!ALLOWED_TARGETS.contains(target)) {
            throw new IllegalArgumentException("target is not allowed: " + target);
        }
        if (rationale.length() < 10) {
            throw new IllegalArgumentException("rationale is too short, provide evidence-based reasoning");
        }
        if (!ALLOWED_RISKS.contains(risk)) {
            throw new IllegalArgumentException("risk is not allowed: " + risk);
        }

        Map<String, Object> params = new LinkedHashMap<>();
        if (arguments.get("params") instanceof Map<?, ?> raw) {
            raw.forEach((key, value) -> params.put(String.valueOf(key), value));
        }

        RemediationProposal proposal = new RemediationProposal(
                "rem-" + UUID.randomUUID(),
                action,
                target,
                rationale,
                risk,
                params
        );
        return objectMapper.writeValueAsString(proposal);
    }
}
