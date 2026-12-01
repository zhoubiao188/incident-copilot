package com.incidentcopilot.agent.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MockLlmClientTest {

    private final MockLlmClient client = new MockLlmClient(new ObjectMapper());

    @Test
    void followsTheInvestigationSequence() {
        List<LlmMessage> messages = new ArrayList<>();
        messages.add(LlmMessage.system("system"));
        messages.add(LlmMessage.user("alert"));

        String[] expectedTools = {
                "get_service_health",
                "query_metrics",
                "query_metrics",
                "search_logs",
                "recent_deploys",
                "search_runbooks",
                "propose_remediation"
        };

        for (String expectedTool : expectedTools) {
            LlmTurn turn = client.next(messages, List.of());

            assertThat(turn.toolCalls()).hasSize(1);
            assertThat(turn.toolCalls().get(0).name()).isEqualTo(expectedTool);
            assertThat(turn.toolCalls().get(0).arguments()).isNotBlank();

            messages.add(LlmMessage.assistant(null, turn.toolCalls()));
            messages.add(LlmMessage.tool(
                    turn.toolCalls().get(0).id(),
                    expectedTool,
                    "{}"
            ));
        }

        LlmTurn finalTurn = client.next(messages, List.of());

        assertThat(finalTurn.hasToolCalls()).isFalse();
        assertThat(finalTurn.content()).contains("根因定位");
        assertThat(finalTurn.content()).contains("payment-service");
    }
}
