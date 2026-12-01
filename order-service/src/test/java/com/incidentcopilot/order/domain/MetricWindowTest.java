package com.incidentcopilot.order.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MetricWindowTest {

    @Test
    void computesPercentilesAndErrorRate() {
        MetricWindow window = new MetricWindow();
        for (int i = 1; i <= 100; i++) {
            window.record(i, i % 10 == 0);
        }

        MetricWindow.Snapshot snapshot = window.snapshot(15);

        assertThat(snapshot.requests()).isEqualTo(100);
        assertThat(snapshot.p50Ms()).isEqualTo(50);
        assertThat(snapshot.p95Ms()).isEqualTo(95);
        assertThat(snapshot.p99Ms()).isEqualTo(99);
        assertThat(snapshot.errorRate()).isEqualTo(0.1);
    }

    @Test
    void returnsZerosWhenEmpty() {
        MetricWindow.Snapshot snapshot = new MetricWindow().snapshot(15);

        assertThat(snapshot.requests()).isZero();
        assertThat(snapshot.p99Ms()).isZero();
        assertThat(snapshot.errorRate()).isZero();
    }
}
