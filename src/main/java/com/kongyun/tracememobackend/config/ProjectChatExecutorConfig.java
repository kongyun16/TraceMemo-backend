package com.kongyun.tracememobackend.config;

import org.springframework.context.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/** 限制并发模型调用及等待队列，避免耗尽Web请求线程。 */
@Configuration
public class ProjectChatExecutorConfig {
    @Bean
    public ThreadPoolTaskExecutor projectChatExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(20);
        executor.setThreadNamePrefix("project-chat-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        return executor;
    }
}
