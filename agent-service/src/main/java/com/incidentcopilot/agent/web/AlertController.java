package com.incidentcopilot.agent.web;

import com.incidentcopilot.agent.core.IncidentService;
import com.incidentcopilot.agent.core.IncidentView;
import com.incidentcopilot.common.Alert;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/agent")
public class AlertController {

    private final IncidentService incidentService;

    public AlertController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @PostMapping("/alerts")
    public IncidentView create(@RequestBody AlertRequest request) {
        Alert alert = new Alert(
                "alert-" + UUID.randomUUID(),
                request.service(),
                request.severity() == null ? "P2" : request.severity(),
                request.title(),
                request.description() == null ? "" : request.description(),
                Instant.now()
        );
        return incidentService.createAndStart(alert);
    }

    public record AlertRequest(String service, String severity, String title, String description) {
    }
}
