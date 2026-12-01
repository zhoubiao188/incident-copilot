package com.incidentcopilot.agent.core;

import com.incidentcopilot.common.Alert;
import com.incidentcopilot.common.IncidentStatus;
import com.incidentcopilot.common.RemediationProposal;

import java.time.Instant;

public record IncidentView(
        String id,
        Alert alert,
        IncidentStatus status,
        Instant createdAt,
        Instant updatedAt,
        String summary,
        RemediationProposal proposal
) {
    public static IncidentView of(Incident incident) {
        return new IncidentView(
                incident.getId(),
                incident.getAlert(),
                incident.getStatus(),
                incident.getCreatedAt(),
                incident.getUpdatedAt(),
                incident.getSummary(),
                incident.getProposal()
        );
    }
}
