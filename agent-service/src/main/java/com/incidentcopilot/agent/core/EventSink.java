package com.incidentcopilot.agent.core;

import com.incidentcopilot.common.AgentEvent;

public interface EventSink {

    void publish(AgentEvent event);
}
