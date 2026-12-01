package com.incidentcopilot.agent.llm;

import java.util.List;

public interface LlmClient {

    LlmTurn next(List<LlmMessage> messages, List<ToolSpec> tools);

    String model();
}
