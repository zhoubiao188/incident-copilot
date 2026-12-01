package com.incidentcopilot.agent.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.incidentcopilot.agent.config.LlmProperties;
import com.incidentcopilot.common.ToolCall;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;

/**
 * OpenAI Chat Completions 兼容客户端（OpenAI / DeepSeek / Qwen / vLLM 等）。
 * 只依赖 RestClient + Jackson，不引入额外 SDK，方便替换供应商。
 */
@Component
@ConditionalOnProperty(name = "app.llm.mock", havingValue = "false")
public class OpenAiCompatibleLlmClient implements LlmClient {

    private final LlmProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiCompatibleLlmClient(LlmProperties properties, ObjectMapper objectMapper) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new IllegalStateException("app.llm.api-key is required when app.llm.mock=false");
        }
        this.properties = properties;
        this.objectMapper = objectMapper;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout((int) properties.timeout().toMillis());

        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    @Override
    public LlmTurn next(List<LlmMessage> messages, List<ToolSpec> tools) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", properties.model());
        body.put("temperature", properties.temperature());
        body.put("tool_choice", "auto");

        ArrayNode messageArray = body.putArray("messages");
        for (LlmMessage message : messages) {
            ObjectNode node = messageArray.addObject();
            node.put("role", message.role());
            if (message.content() != null) {
                node.put("content", message.content());
            }
            if (message.toolCallId() != null) {
                node.put("tool_call_id", message.toolCallId());
            }
            if (message.name() != null) {
                node.put("name", message.name());
            }
            if (!message.toolCalls().isEmpty()) {
                ArrayNode toolCalls = node.putArray("tool_calls");
                for (ToolCall call : message.toolCalls()) {
                    ObjectNode toolCall = toolCalls.addObject();
                    toolCall.put("id", call.id());
                    toolCall.put("type", "function");
                    ObjectNode function = toolCall.putObject("function");
                    function.put("name", call.name());
                    function.put("arguments", call.arguments());
                }
            }
        }

        if (!tools.isEmpty()) {
            ArrayNode toolArray = body.putArray("tools");
            for (ToolSpec tool : tools) {
                ObjectNode toolNode = toolArray.addObject();
                toolNode.put("type", "function");
                ObjectNode function = toolNode.putObject("function");
                function.put("name", tool.name());
                function.put("description", tool.description());
                function.set("parameters", objectMapper.valueToTree(tool.parameters()));
            }
        }

        String response;
        try {
            response = restClient.post()
                    .uri(properties.chatPath())
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (Exception e) {
            throw new IllegalStateException("LLM request failed: " + e.getMessage(), e);
        }

        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode choice = root.path("choices").path(0);
            JsonNode message = choice.path("message");

            String content = message.hasNonNull("content") ? message.get("content").asText() : null;
            List<ToolCall> toolCalls = new ArrayList<>();
            for (JsonNode toolCall : message.path("tool_calls")) {
                toolCalls.add(new ToolCall(
                        toolCall.path("id").asText(),
                        toolCall.path("function").path("name").asText(),
                        toolCall.path("function").path("arguments").asText("{}")
                ));
            }
            String finishReason = choice.hasNonNull("finish_reason")
                    ? choice.get("finish_reason").asText()
                    : null;
            return new LlmTurn(content, toolCalls, finishReason);
        } catch (Exception e) {
            throw new IllegalStateException("failed to parse LLM response: " + response, e);
        }
    }

    @Override
    public String model() {
        return properties.model();
    }
}
