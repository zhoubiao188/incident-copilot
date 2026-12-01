package com.incidentcopilot.agent.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidentcopilot.agent.tool.AgentTool;
import com.incidentcopilot.agent.tool.ToolRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.List;
import java.util.concurrent.Executor;

@Configuration
@EnableConfigurationProperties({AgentProperties.class, LlmProperties.class, ServiceEndpoints.class})
public class AgentConfig {

    @Bean(name = "agentExecutor")
    public Executor agentExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("agent-");
        executor.initialize();
        return executor;
    }

    @Bean
    public ToolRegistry toolRegistry(List<AgentTool> tools,
                                     ObjectMapper objectMapper,
                                     AgentProperties properties) {
        return new ToolRegistry(
                tools,
                objectMapper,
                properties.toolTimeout(),
                properties.maxToolOutputChars()
        );
    }
}
