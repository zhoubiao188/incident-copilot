package com.incidentcopilot.agent.core;

import com.incidentcopilot.common.Alert;
import com.incidentcopilot.common.IncidentStatus;
import com.incidentcopilot.common.RemediationProposal;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

public class Incident {

    private final String id;
    private final Alert alert;
    private final Instant createdAt;
    private final AtomicLong sequence = new AtomicLong();

    private volatile IncidentStatus status = IncidentStatus.OPEN;
    private volatile Instant updatedAt;
    private volatile String summary;
    private volatile RemediationProposal proposal;

    public Incident(String id, Alert alert) {
        this.id = id;
        this.alert = alert;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public long nextSeq() {
        return sequence.incrementAndGet();
    }

    public String getId() {
        return id;
    }

    public Alert getAlert() {
        return alert;
    }

    public IncidentStatus getStatus() {
        return status;
    }

    public void setStatus(IncidentStatus status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
        this.updatedAt = Instant.now();
    }

    public RemediationProposal getProposal() {
        return proposal;
    }

    public void setProposal(RemediationProposal proposal) {
        this.proposal = proposal;
        this.updatedAt = Instant.now();
    }
}
