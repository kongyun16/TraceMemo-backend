package com.kongyun.tracememobackend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** 限制并发模型调用及等待队列，避免耗尽Web请求线程。 */
@Configuration
public class ProjectChatExecutorConfig {

    @Bean(destroyMethod = "shutdownNow")
    public ThreadPoolExecutor projectChatExecutor() {
        AtomicInteger threadNumber = new AtomicInteger();
        ThreadFactory threadFactory = task -> {
            Thread thread = new Thread(task);
            thread.setName("project-chat-" + threadNumber.incrementAndGet());
            return thread;
        };

        // 队列满时直接拒绝，由聊天服务保存失败状态并提示用户重试。
        return new ThreadPoolExecutor(
                4,
                4,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(20),
                threadFactory,
                new ThreadPoolExecutor.AbortPolicy());
    }
}
