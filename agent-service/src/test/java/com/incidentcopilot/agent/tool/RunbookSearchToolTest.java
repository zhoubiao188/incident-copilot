package com.incidentcopilot.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RunbookSearchToolTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final RunbookRepository repository = new RunbookRepository(List.of(
            new Runbook("payment-timeout.md", "支付超时排查",
                    "payment timeout connection pool read timeout rollback v2.3.1"),
            new Runbook("high-latency.md", "接口延迟排查",
                    "latency metrics logs deploy"),
            new Runbook("rollback-policy.md", "回滚规范",
                    "rollback approval risk restart")
    ));

    private final RunbookSearchTool tool = new RunbookSearchTool(repository, objectMapper);

    @Test
    void ranksTheMostRelevantRunbookFirst() throws Exception {
        String json = tool.execute(Map.of("query", "payment timeout connection pool"));

        JsonNode matches = objectMapper.readTree(json).path("matches");

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).path("title").asText()).isEqualTo("支付超时排查");
        assertThat(matches.get(0).path("score").asInt()).isPositive();
    }

    @Test
    void returnsEmptyMatchesWhenNothingIsRelevant() throws Exception {
        String json = tool.execute(Map.of("query", "zzzz-not-found"));

        JsonNode root = objectMapper.readTree(json);

        assertThat(root.path("matches")).isEmpty();
        assertThat(root.path("message").asText()).contains("no runbook");
    }
}
