package com.incidentcopilot.payment.web;

import com.incidentcopilot.payment.domain.FaultState;
import com.incidentcopilot.payment.domain.LogBuffer;
import com.incidentcopilot.payment.domain.MetricWindow;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/internal")
public class InternalController {

    private final FaultState faultState;
    private final MetricWindow metrics;
    private final LogBuffer logs;

    public InternalController(FaultState faultState, MetricWindow metrics, LogBuffer logs) {
        this.faultState = faultState;
        this.metrics = metrics;
        this.logs = logs;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "payment-service");
        body.put("status", faultState.mode() == FaultState.Mode.NORMAL ? "UP" : "DEGRADED");
        body.put("faultMode", faultState.mode().name());
        body.put("uptimeSeconds", ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
        body.put("time", Instant.now());
        return body;
    }

    @GetMapping("/metrics")
    public Map<String, Object> metrics(@RequestParam(defaultValue = "15") int windowMinutes) {
        MetricWindow.Snapshot snapshot = metrics.snapshot(windowMinutes);
        boolean degraded = faultState.mode() != FaultState.Mode.NORMAL;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "payment-service");
        body.put("windowMinutes", windowMinutes);
        body.put("requests", snapshot.requests());
        body.put("p50Ms", snapshot.p50Ms());
        body.put("p95Ms", snapshot.p95Ms());
        body.put("p99Ms", snapshot.p99Ms());
        body.put("avgMs", snapshot.avgMs());
        body.put("errorRate", snapshot.errorRate());
        body.put("qps", snapshot.qps());
        body.put("pool", Map.of(
                "name", "HikariPool-2",
                "active", degraded ? 27 : 3,
                "max", 30,
                "pending", degraded ? 11 : 0
        ));
        body.put("faultMode", faultState.mode().name());
        return body;
    }

    @GetMapping("/logs")
    public List<LogBuffer.LogEntry> logs(@RequestParam(required = false) String keyword,
                                         @RequestParam(defaultValue = "50") int limit) {
        return logs.search(keyword, limit);
    }

    @PostMapping("/admin/fault")
    public Map<String, Object> setFault(@RequestBody FaultRequest request) {
        faultState.set(request.mode());
        logs.warn("fault mode changed to " + faultState.mode().name() + " (demo injection)");
        return state();
    }

    @PostMapping("/admin/rollback")
    public Map<String, Object> rollback() {
        faultState.set(FaultState.Mode.NORMAL);
        logs.info("rollback applied: payment-service v2.3.0, readTimeout restored to 800ms");
        return Map.of(
                "service", "payment-service",
                "action", "ROLLBACK_DEPLOY",
                "fromVersion", "v2.3.1",
                "toVersion", "v2.3.0",
                "faultMode", faultState.mode().name(),
                "message", "payment-service rolled back to v2.3.0"
        );
    }

    @PostMapping("/admin/restart")
    public Map<String, Object> restart() {
        faultState.set(FaultState.Mode.NORMAL);
        logs.info("service restart simulated, fault mode restored to NORMAL");
        return Map.of(
                "service", "payment-service",
                "action", "RESTART_SERVICE",
                "faultMode", faultState.mode().name(),
                "message", "payment-service restarted"
        );
    }

    @GetMapping("/admin/state")
    public Map<String, Object> state() {
        return Map.of(
                "service", "payment-service",
                "faultMode", faultState.mode().name(),
                "version", "v2.3.1"
        );
    }

    public record FaultRequest(String mode) {
    }
}
