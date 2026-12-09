package com.kongyun.tracememobackend.config;

import com.kongyun.tracememobackend.ai.ProjectQuestionService;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;

import org.springframework.context.annotation.*;

@Configuration
public class ProjectQuestionConfig {
    @Bean
    public ProjectQuestionService projectQuestionService(ChatModel chatModel) {
        return AiServices.create(ProjectQuestionService.class, chatModel);
    }
}
