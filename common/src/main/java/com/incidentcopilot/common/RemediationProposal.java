package com.incidentcopilot.common;

import java.util.Map;

/**
 * Agent 给出的修复建议。注意：它只是建议，必须经过人工审批才会执行。
 */
public record RemediationProposal(
        String id,
        String action,
        String target,
        String rationale,
        String risk,
        Map<String, Object> params
) {
    public RemediationProposal {
        if (params == null) {
            params = Map.of();
        }
    }
}
