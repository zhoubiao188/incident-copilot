package com.incidentcopilot.agent.tool;

import com.incidentcopilot.agent.config.ServiceEndpoints;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ServiceHttpClient {

    private final ServiceEndpoints endpoints;
    private final RestClient restClient;

    public ServiceHttpClient(ServiceEndpoints endpoints) {
        this.endpoints = endpoints;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1000);
        factory.setReadTimeout(2500);

        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public String get(String service, String path, Object... uriVariables) {
        return restClient.get()
                .uri(endpoints.baseUrl(service) + path, uriVariables)
                .retrieve()
                .body(String.class);
    }

    public String post(String service, String path, Object body) {
        return restClient.post()
                .uri(endpoints.baseUrl(service) + path)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
    }
}
