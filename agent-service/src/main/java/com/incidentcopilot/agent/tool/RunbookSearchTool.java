package com.incidentcopilot.agent.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 轻量 RAG：不引入向量库，用关键词加权检索运行手册，足够覆盖“手册数量不多但需要快速定位”的场景。
 */
@Component
public class RunbookSearchTool implements AgentTool {

    private static final int EXCERPT_LENGTH = 1200;

    private final RunbookRepository repository;
    private final ObjectMapper objectMapper;

    public RunbookSearchTool(RunbookRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "search_runbooks";
    }

    @Override
    public String description() {
        return "检索运维手册，返回最相关的处理步骤。查询词可以包含现象、服务名、错误关键字。";
    }

    @Override
    public Map<String, Object> parameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "query", Map.of(
                                "type", "string",
                                "description", "自然语言或关键字查询"
                        )
                ),
                "required", List.of("query")
        );
    }

    @Override
    public String execute(Map<String, Object> arguments) throws Exception {
        String query = ToolArgs.string(arguments, "query").toLowerCase();
        List<String> tokens = Arrays.stream(query.split("[\\s,，。;；:：/()（）]+"))
                .filter(token -> !token.isBlank())
                .distinct()
                .toList();

        List<ScoredRunbook> scored = new ArrayList<>();
        for (Runbook runbook : repository.all()) {
            String title = runbook.title().toLowerCase();
            String content = runbook.content().toLowerCase();
            int score = 0;
            for (String token : tokens) {
                score += occurrences(title, token) * 5;
                score += occurrences(content, token);
            }
            if (score > 0) {
                scored.add(new ScoredRunbook(runbook, score));
            }
        }
        scored.sort(Comparator.comparingInt(ScoredRunbook::score).reversed());

        if (scored.isEmpty()) {
            return objectMapper.writeValueAsString(Map.of(
                    "matches", List.of(),
                    "message", "no runbook matched the query"
            ));
        }

        List<Map<String, Object>> matches = scored.stream()
                .limit(2)
                .map(item -> {
                    Map<String, Object> match = new LinkedHashMap<>();
                    match.put("title", item.runbook().title());
                    match.put("score", item.score());
                    match.put("excerpt", excerpt(item.runbook().content()));
                    return match;
                })
                .toList();

        return objectMapper.writeValueAsString(Map.of("matches", matches));
    }

    private static int occurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static String excerpt(String content) {
        return content.length() <= EXCERPT_LENGTH
                ? content
                : content.substring(0, EXCERPT_LENGTH) + "...[truncated]";
    }

    private record ScoredRunbook(Runbook runbook, int score) {
    }
}
