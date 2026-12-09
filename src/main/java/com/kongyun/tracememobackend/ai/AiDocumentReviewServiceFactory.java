package com.kongyun.tracememobackend.ai;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiDocumentReviewServiceFactory {
    @Resource
    private ChatModel chatModel;
    @Bean
    public AiDocumentReviewService aiDocumentReviewService(){
        return AiServices.create(AiDocumentReviewService.class,chatModel);
    }
}
