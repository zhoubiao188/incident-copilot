package com.incidentcopilot.agent.core;

import com.incidentcopilot.common.AgentEvent;
import com.incidentcopilot.common.Alert;
import com.incidentcopilot.common.IncidentStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

@Service
public class IncidentService {

    private final IncidentStore store;
    private final AgentRunner runner;
    private final EventSink eventSink;
    private final ApprovalGate approvalGate;
    private final Executor executor;

    public IncidentService(IncidentStore store,
                           AgentRunner runner,
                           EventSink eventSink,
                           ApprovalGate approvalGate,
                           @Qualifier("agentExecutor") Executor executor) {
        this.store = store;
        this.runner = runner;
        this.eventSink = eventSink;
        this.approvalGate = approvalGate;
        this.executor = executor;
    }

    public IncidentView createAndStart(Alert alert) {
        Incident incident = new Incident(UUID.randomUUID().toString(), alert);
        store.put(incident);
        publish(incident, "incident_created", Map.of("alert", alert));
        executor.execute(() -> runner.run(incident));
        return IncidentView.of(incident);
    }

    public List<IncidentView> list() {
        return store.list().stream().map(IncidentView::of).toList();
    }

    public IncidentView get(String id) {
        return IncidentView.of(store.get(id));
    }

    public void approve(String id, boolean approved) {
        Incident incident = store.get(id);
        if (incident.getStatus() != IncidentStatus.AWAITING_APPROVAL) {
            throw new IllegalStateException("incident is not awaiting approval: " + id);
        }
        if (!approvalGate.resolve(id, approved)) {
            throw new IllegalStateException("approval window is not open: " + id);
        }
    }

    private void publish(Incident incident, String type, Map<String, Object> data) {
        eventSink.publish(new AgentEvent(
                incident.getId(),
                incident.nextSeq(),
                type,
                Instant.now(),
                data
        ));
    }
}
