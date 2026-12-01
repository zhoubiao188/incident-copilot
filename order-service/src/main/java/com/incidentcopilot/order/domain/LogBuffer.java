package com.incidentcopilot.order.domain;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 内存日志环，给 Agent 的 search_logs 工具提供检索数据。
 * 生产环境替换成 Loki / Elasticsearch 查询即可，工具协议不变。
 */
@Component
public class LogBuffer {

    private static final int MAX_ENTRIES = 1000;

    private final Deque<LogEntry> entries = new ArrayDeque<>();

    public synchronized void info(String message) {
        add("INFO", message);
    }

    public synchronized void warn(String message) {
        add("WARN", message);
    }

    public synchronized void error(String message) {
        add("ERROR", message);
    }

    private void add(String level, String message) {
        entries.addLast(new LogEntry(Instant.now(), level, message));
        while (entries.size() > MAX_ENTRIES) {
            entries.removeFirst();
        }
    }

    public synchronized List<LogEntry> search(String keyword, int limit) {
        int max = Math.max(1, Math.min(limit, 200));
        List<LogEntry> result = new ArrayList<>();
        String needle = keyword == null ? "" : keyword.trim().toLowerCase();

        var iterator = entries.descendingIterator();
        while (iterator.hasNext() && result.size() < max) {
            LogEntry entry = iterator.next();
            if (needle.isEmpty() || entry.message().toLowerCase().contains(needle)) {
                result.add(entry);
            }
        }
        return result;
    }

    public record LogEntry(Instant at, String level, String message) {
    }
}
