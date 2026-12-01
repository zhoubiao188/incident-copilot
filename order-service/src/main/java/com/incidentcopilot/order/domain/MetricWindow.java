package com.incidentcopilot.order.domain;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/**
 * 一个极简的滑动窗口指标器，避免为了演示引入 Prometheus。
 * 真实项目可以把这些数据替换成 Prometheus / Micrometer 查询。
 */
@Component
public class MetricWindow {

    private static final int MAX_SAMPLES = 5000;

    private final Deque<Sample> samples = new ArrayDeque<>();

    public synchronized void record(long durationMs, boolean error) {
        samples.addLast(new Sample(System.currentTimeMillis(), durationMs, error));
        while (samples.size() > MAX_SAMPLES) {
            samples.removeFirst();
        }
    }

    public synchronized Snapshot snapshot(int windowMinutes) {
        int minutes = Math.max(1, windowMinutes);
        long cutoff = System.currentTimeMillis() - minutes * 60_000L;

        List<Long> durations = new ArrayList<>();
        long errors = 0;
        for (Sample sample : samples) {
            if (sample.at() >= cutoff) {
                durations.add(sample.durationMs());
                if (sample.error()) {
                    errors++;
                }
            }
        }
        Collections.sort(durations);

        int count = durations.size();
        double avg = count == 0 ? 0 : durations.stream().mapToLong(Long::longValue).average().orElse(0);
        double errorRate = count == 0 ? 0 : (double) errors / count;
        double qps = count / (minutes * 60.0);

        return new Snapshot(
                count,
                round(percentile(durations, 0.50)),
                round(percentile(durations, 0.95)),
                round(percentile(durations, 0.99)),
                round(avg),
                round4(errorRate),
                round4(qps)
        );
    }

    private static double percentile(List<Long> sorted, double p) {
        if (sorted.isEmpty()) {
            return 0;
        }
        int index = (int) Math.ceil(p * sorted.size()) - 1;
        index = Math.max(0, Math.min(index, sorted.size() - 1));
        return sorted.get(index);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    public record Sample(long at, long durationMs, boolean error) {
    }

    public record Snapshot(
            int requests,
            double p50Ms,
            double p95Ms,
            double p99Ms,
            double avgMs,
            double errorRate,
            double qps
    ) {
    }
}
