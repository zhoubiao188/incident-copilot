package com.incidentcopilot.common;

import java.time.Instant;
import java.util.Map;

/**
 * 通过 SSE 推给前端的一条 Agent 事件。
 */
public record AgentEvent(
        String incidentId,
        long seq,
        String type,
        Instant at,
        Map<String, Object> data
) {
}
