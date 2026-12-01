package com.incidentcopilot.agent.prompt;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class SystemPrompt implements SystemPromptSource {

    private final String text;

    public SystemPrompt(@Value("classpath:prompts/system.md") Resource resource) throws IOException {
        this.text = resource.getContentAsString(StandardCharsets.UTF_8);
    }

    @Override
    public String text() {
        return text;
    }
}
