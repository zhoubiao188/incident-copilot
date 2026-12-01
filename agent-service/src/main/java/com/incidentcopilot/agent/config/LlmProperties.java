package com.incidentcopilot.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.llm")
public record LlmProperties(
        boolean mock,
        String baseUrl,
        String apiKey,
        String model,
        String chatPath,
        double temperature,
        Duration timeout
) {
}
