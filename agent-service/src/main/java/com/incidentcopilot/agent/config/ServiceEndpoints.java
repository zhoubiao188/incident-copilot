package com.incidentcopilot.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.services")
public record ServiceEndpoints(String orderUrl, String paymentUrl) {

    public String baseUrl(String service) {
        return switch (service) {
            case "order-service" -> orderUrl;
            case "payment-service" -> paymentUrl;
            default -> throw new IllegalArgumentException(
                    "unknown service: " + service + ", allowed: order-service, payment-service");
        };
    }
}
