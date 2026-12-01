package com.incidentcopilot.agent.core;

import com.incidentcopilot.common.AgentEvent;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 事故事件总线：
 * 1) 把事件实时推给所有 SSE 订阅者；
 * 2) 保留最近 500 条，前端断线重连时用 Last-Event-ID 补发，避免“刷新页面就丢推理过程”。
 */
@Component
public class IncidentEventBus implements EventSink {

    private static final int MAX_HISTORY = 500;

    private final Map<String, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final Map<String, List<AgentEvent>> history = new ConcurrentHashMap<>();

    @Override
    public void publish(AgentEvent event) {
        List<AgentEvent> events = history.computeIfAbsent(event.incidentId(), key -> new ArrayList<>());
        synchronized (events) {
            events.add(event);
            while (events.size() > MAX_HISTORY) {
                events.remove(0);
            }
        }

        CopyOnWriteArrayList<SseEmitter> subscribers = emitters.get(event.incidentId());
        if (subscribers == null) {
            return;
        }
        for (SseEmitter emitter : subscribers) {
            try {
                send(emitter, event);
            } catch (Exception e) {
                subscribers.remove(emitter);
            }
        }
    }

    public SseEmitter subscribe(String incidentId, long lastEventId) {
        SseEmitter emitter = new SseEmitter(0L);
        try {
            for (AgentEvent event : history(incidentId, lastEventId)) {
                send(emitter, event);
            }
        } catch (Exception e) {
            emitter.completeWithError(e);
            return emitter;
        }

        CopyOnWriteArrayList<SseEmitter> subscribers =
                emitters.computeIfAbsent(incidentId, key -> new CopyOnWriteArrayList<>());
        subscribers.add(emitter);

        Runnable cleanup = () -> subscribers.remove(emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(error -> cleanup.run());
        return emitter;
    }

    public List<AgentEvent> history(String incidentId, long lastEventId) {
        List<AgentEvent> events = history.get(incidentId);
        if (events == null) {
            return List.of();
        }
        synchronized (events) {
            return events.stream()
                    .filter(event -> event.seq() > lastEventId)
                    .toList();
        }
    }

    private void send(SseEmitter emitter, AgentEvent event) throws Exception {
        emitter.send(SseEmitter.event()
                .id(Long.toString(event.seq()))
                .data(event, MediaType.APPLICATION_JSON));
    }
}
