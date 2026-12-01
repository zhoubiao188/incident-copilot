package com.incidentcopilot.payment.web;

import com.incidentcopilot.payment.domain.FaultState;
import com.incidentcopilot.payment.domain.LogBuffer;
import com.incidentcopilot.payment.domain.MetricWindow;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/payment")
public class PaymentController {

    private final FaultState faultState;
    private final MetricWindow metrics;
    private final LogBuffer logs;

    public PaymentController(FaultState faultState, MetricWindow metrics, LogBuffer logs) {
        this.faultState = faultState;
        this.metrics = metrics;
        this.logs = logs;
    }

    @GetMapping("/payments/{id}")
    public ResponseEntity<Map<String, Object>> pay(@PathVariable String id) {
        long start = System.nanoTime();
        try {
            if (faultState.mode() == FaultState.Mode.SLOW) {
                Thread.sleep(1500);
            }
            if (faultState.mode() == FaultState.Mode.ERROR) {
                throw new IllegalStateException("payment gateway declined the request (simulated)");
            }

            long elapsed = elapsedMs(start);
            metrics.record(elapsed, false);
            logs.info("payment " + id + " succeeded in " + elapsed + "ms");
            return ResponseEntity.ok(Map.of(
                    "paymentId", id,
                    "status", "SUCCESS",
                    "latencyMs", elapsed,
                    "channel", "mock-gateway"
            ));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            long elapsed = elapsedMs(start);
            metrics.record(elapsed, true);
            logs.error("payment " + id + " interrupted after " + elapsed + "ms");
            return ResponseEntity.status(500).body(Map.of("paymentId", id, "status", "ERROR"));
        } catch (Exception e) {
            long elapsed = elapsedMs(start);
            metrics.record(elapsed, true);
            logs.error("payment " + id + " failed in " + elapsed + "ms: " + e.getMessage());
            return ResponseEntity.status(500).body(Map.of(
                    "paymentId", id,
                    "status", "ERROR",
                    "detail", e.getMessage()
            ));
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
