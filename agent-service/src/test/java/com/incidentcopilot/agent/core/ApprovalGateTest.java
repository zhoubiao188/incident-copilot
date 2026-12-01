package com.incidentcopilot.agent.core;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

class ApprovalGateTest {

    private final ApprovalGate gate = new ApprovalGate();

    @Test
    void resolvesApprovedGate() {
        CompletableFuture<Boolean> future = gate.open("incident-1");

        assertThat(gate.resolve("incident-1", true)).isTrue();
        assertThat(gate.await(future, Duration.ofSeconds(1))).isTrue();
    }

    @Test
    void resolvesRejectedGate() {
        CompletableFuture<Boolean> future = gate.open("incident-2");

        assertThat(gate.resolve("incident-2", false)).isTrue();
        assertThat(gate.await(future, Duration.ofSeconds(1))).isFalse();
    }

    @Test
    void timesOutWhenNobodyApproves() {
        CompletableFuture<Boolean> future = gate.open("incident-3");

        assertThat(gate.await(future, Duration.ofMillis(50))).isFalse();
    }

    @Test
    void cannotResolveUnknownIncident() {
        assertThat(gate.resolve("missing", true)).isFalse();
    }
}
