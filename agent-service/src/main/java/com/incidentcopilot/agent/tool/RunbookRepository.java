package com.incidentcopilot.agent.tool;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

@Component
public class RunbookRepository {

    private final List<Runbook> runbooks;

    public RunbookRepository() {
        this.runbooks = load();
    }

    RunbookRepository(List<Runbook> runbooks) {
        this.runbooks = List.copyOf(runbooks);
    }

    public List<Runbook> all() {
        return runbooks;
    }

    private static List<Runbook> load() {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:runbooks/*.md");
            List<Runbook> result = new ArrayList<>();
            for (Resource resource : resources) {
                String content = resource.getContentAsString(StandardCharsets.UTF_8);
                String title = Arrays.stream(content.split("\n"))
                        .filter(line -> line.startsWith("# "))
                        .findFirst()
                        .map(line -> line.substring(2).trim())
                        .orElse(resource.getFilename());
                result.add(new Runbook(resource.getFilename(), title, content));
            }
            result.sort(Comparator.comparing(Runbook::id));
            return List.copyOf(result);
        } catch (IOException e) {
            throw new IllegalStateException("failed to load runbooks", e);
        }
    }
}
