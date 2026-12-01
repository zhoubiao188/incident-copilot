package com.incidentcopilot.agent.web;

import com.incidentcopilot.agent.core.IncidentEventBus;
import com.incidentcopilot.agent.core.IncidentService;
import com.incidentcopilot.agent.core.IncidentView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/agent")
public class IncidentController {

    private final IncidentService incidentService;
    private final IncidentEventBus eventBus;

    public IncidentController(IncidentService incidentService, IncidentEventBus eventBus) {
        this.incidentService = incidentService;
        this.eventBus = eventBus;
    }

    @GetMapping("/incidents")
    public List<IncidentView> list() {
        return incidentService.list();
    }

    @GetMapping("/incidents/{id}")
    public IncidentView get(@PathVariable String id) {
        return incidentService.get(id);
    }

    @PostMapping("/incidents/{id}/approve")
    public Map<String, Object> approve(@PathVariable String id,
                                       @RequestBody ApprovalRequest request) {
        incidentService.approve(id, request.approved());
        return Map.of("accepted", true, "approved", request.approved());
    }

    /**
     * SSE 事件流。EventSource 断线重连会自动带上 Last-Event-ID，服务端从历史缓冲补发。
     */
    @GetMapping("/incidents/{id}/stream")
    public SseEmitter stream(@PathVariable String id,
                             @RequestParam(required = false) Long lastEventId,
                             @RequestHeader(value = "Last-Event-ID", required = false) Long headerLastEventId) {
        incidentService.get(id);
        long from = headerLastEventId != null
                ? headerLastEventId
                : (lastEventId == null ? 0 : lastEventId);
        return eventBus.subscribe(id, from);
    }

    public record ApprovalRequest(boolean approved) {
    }
}
