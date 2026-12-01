package com.incidentcopilot.agent.core;

import com.incidentcopilot.common.AgentEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class IncidentEventBusTest {

    @Test
    void replaysOnlyEventsAfterLastEventId() {
        IncidentEventBus bus = new IncidentEventBus();
        bus.publish(event(1));
        bus.publish(event(2));
        bus.publish(event(3));

        assertThat(bus.history("incident-1", 1))
                .extracting(AgentEvent::seq)
                .containsExactly(2L, 3L);
    }

    private static AgentEvent event(long seq) {
        return new AgentEvent("incident-1", seq, "test", Instant.now(), Map.of("seq", seq));
    }
}
