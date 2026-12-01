package com.incidentcopilot.agent.core;

import com.incidentcopilot.agent.tool.ServiceHttpClient;
import com.incidentcopilot.common.RemediationProposal;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * 修复执行器。只允许两个白名单动作，避免模型“自由发挥”调用任意接口。
 */
@Component
public class HttpRemediationExecutor implements RemediationExecutor {

    private static final Set<String> ALLOWED_ACTIONS = Set.of("ROLLBACK_DEPLOY", "RESTART_SERVICE");

    private final ServiceHttpClient serviceHttpClient;

    public HttpRemediationExecutor(ServiceHttpClient serviceHttpClient) {
        this.serviceHttpClient = serviceHttpClient;
    }

    @Override
    public String execute(RemediationProposal proposal) {
        if (!ALLOWED_ACTIONS.contains(proposal.action())) {
            throw new IllegalArgumentException("remediation action is not allowed: " + proposal.action());
        }

        String path = switch (proposal.action()) {
            case "ROLLBACK_DEPLOY" -> "/internal/admin/rollback";
            case "RESTART_SERVICE" -> "/internal/admin/restart";
            default -> throw new IllegalArgumentException("unsupported action: " + proposal.action());
        };

        return serviceHttpClient.post(proposal.target(), path, Map.of());
    }
}
