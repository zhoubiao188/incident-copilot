package com.incidentcopilot.order.web;

import com.incidentcopilot.order.domain.FaultState;
import com.incidentcopilot.order.domain.LogBuffer;
import com.incidentcopilot.order.domain.MetricWindow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.util.Map;

@RestController
@RequestMapping("/api/order")
public class OrderController {

    private static final Logger log = LoggerFactory.getLogger(OrderController.class);

    private final RestClient paymentRestClient;
    private final FaultState faultState;
    private final MetricWindow metrics;
    private final LogBuffer logs;

    public OrderController(RestClient paymentRestClient,
                           FaultState faultState,
                           MetricWindow metrics,
                           LogBuffer logs) {
        this.paymentRestClient = paymentRestClient;
        this.faultState = faultState;
        this.metrics = metrics;
        this.logs = logs;
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<Map<String, Object>> getOrder(@PathVariable String id) {
        long start = System.nanoTime();
        try {
            if (faultState.mode() == FaultState.Mode.PAYMENT_TIMEOUT) {
                // 模拟故障期间订单服务自身的额外排队耗时，让 P99 更接近真实告警值。
                Thread.sleep(350);
            }
            String payment = paymentRestClient.get()
                    .uri("/api/payment/payments/{id}", id)
                    .retrieve()
                    .body(String.class);

            long elapsed = elapsedMs(start);
            metrics.record(elapsed, false);
            logs.info("order " + id + " served in " + elapsed + "ms, payment=" + payment);
            return ResponseEntity.ok(Map.of(
                    "orderId", id,
                    "status", "PAID",
                    "latencyMs", elapsed,
                    "payment", payment
            ));
        } catch (Exception e) {
            long elapsed = elapsedMs(start);
            metrics.record(elapsed, true);
            String reason = rootMessage(e);
            logs.error("order " + id + " failed in " + elapsed + "ms: payment call error: " + reason);
            log.warn("order {} failed after {}ms: {}", id, elapsed, reason);
            return ResponseEntity.status(503).body(Map.of(
                    "orderId", id,
                    "status", "PAYMENT_UNAVAILABLE",
                    "latencyMs", elapsed,
                    "detail", reason
            ));
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank() ? current.getClass().getSimpleName() : message;
    }
}
