package com.incidentcopilot.agent.tool;

import java.util.Map;

public interface AgentTool {

    String name();

    String description();

    Map<String, Object> parameters();

    String execute(Map<String, Object> arguments) throws Exception;
}
