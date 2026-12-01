package com.incidentcopilot.agent.web;

import com.incidentcopilot.agent.core.DemoService;
import com.incidentcopilot.agent.core.IncidentView;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/agent/demo")
public class DemoController {

    private final DemoService demoService;

    public DemoController(DemoService demoService) {
        this.demoService = demoService;
    }

    @PostMapping("/incidents")
    public IncidentView createDemoIncident() {
        return demoService.createDemoIncident();
    }
}
