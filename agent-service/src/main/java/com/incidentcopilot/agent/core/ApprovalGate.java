package com.incidentcopilot.agent.core;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 人工审批门。危险动作在这里被阻塞，直到人点“批准”或“拒绝”。
 */
@Component
public class ApprovalGate {

    private final Map<String, CompletableFuture<Boolean>> gates = new ConcurrentHashMap<>();

    public CompletableFuture<Boolean> open(String incidentId) {
        return gates.computeIfAbsent(incidentId, key -> new CompletableFuture<>());
    }

    public boolean await(CompletableFuture<Boolean> gate, Duration timeout) {
        try {
            return gate.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException e) {
            return false;
        }
    }

    public boolean resolve(String incidentId, boolean approved) {
        CompletableFuture<Boolean> gate = gates.get(incidentId);
        return gate != null && gate.complete(approved);
    }

    public void clear(String incidentId) {
        gates.remove(incidentId);
    }
}
