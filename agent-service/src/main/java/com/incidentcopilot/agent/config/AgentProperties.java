package com.incidentcopilot.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.agent")
public record AgentProperties(
        int maxSteps,
        Duration toolTimeout,
        int maxToolOutputChars,
        Duration approvalTimeout
) {
}
