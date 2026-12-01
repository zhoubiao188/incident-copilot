package com.incidentcopilot.agent.core;

import com.incidentcopilot.agent.tool.ServiceHttpClient;
import com.incidentcopilot.common.Alert;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

/**
 * 一键演示：注入故障 -> 制造流量 -> 创建事故 -> 启动 Agent。
 */
@Service
public class DemoService {

    private final ServiceHttpClient serviceHttpClient;
    private final IncidentService incidentService;
    private final ExecutorService trafficExecutor = Executors.newFixedThreadPool(10, runnable -> {
        Thread thread = new Thread(runnable, "demo-traffic");
        thread.setDaemon(true);
        return thread;
    });

    public DemoService(ServiceHttpClient serviceHttpClient, IncidentService incidentService) {
        this.serviceHttpClient = serviceHttpClient;
        this.incidentService = incidentService;
    }

    public IncidentView createDemoIncident() {
        try {
            serviceHttpClient.post("payment-service", "/internal/admin/fault", Map.of("mode", "SLOW"));
            serviceHttpClient.post("order-service", "/internal/admin/fault", Map.of("mode", "PAYMENT_TIMEOUT"));
        } catch (Exception e) {
            throw new IllegalStateException(
                    "failed to inject demo fault, make sure order-service and payment-service are running: "
                            + e.getMessage(), e);
        }

        warmUpTraffic();
        sleep(1800);

        Alert alert = new Alert(
                "alert-" + UUID.randomUUID(),
                "order-service",
                "P1",
                "订单接口 P99 超过 1s，错误率升高",
                "近 5 分钟 order-service /api/order/orders 接口 P99 约 1.2s，5xx 比例接近 100%，"
                        + "日志出现大量支付调用超时。",
                Instant.now()
        );
        return incidentService.createAndStart(alert);
    }

    private void warmUpTraffic() {
        List<CompletableFuture<Void>> futures = IntStream.range(0, 20)
                .mapToObj(index -> CompletableFuture.runAsync(() -> {
                    try {
                        serviceHttpClient.get(
                                "order-service",
                                "/api/order/orders/demo-{id}",
                                "demo-" + index
                        );
                    } catch (Exception ignored) {
                        // 故障演练中请求失败是预期行为，指标和日志已经记录。
                    }
                }, trafficExecutor))
                .toList();

        try {
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                    .get(8, TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // 超时也继续，已有样本足够 Agent 判断。
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    public void shutdown() {
        trafficExecutor.shutdownNow();
    }
}
