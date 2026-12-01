package com.incidentcopilot.common;

import java.time.Instant;

/**
 * 一条来自告警平台的事件。真实环境里可以来自 Prometheus Alertmanager、夜莺、Zabbix 等。
 */
public record Alert(
        String id,
        String service,
        String severity,
        String title,
        String description,
        Instant firedAt
) {
    public Alert {
        if (service == null || service.isBlank()) {
            throw new IllegalArgumentException("service is required");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title is required");
        }
        if (firedAt == null) {
            firedAt = Instant.now();
        }
    }
}
