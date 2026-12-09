package com.kongyun.tracememobackend.manager;

import com.kongyun.tracememobackend.mapper.DocumentMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 只处理已提交的删除任务，COS删除失败时保留任务供下次重试。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DocumentObjectCleanup {
    private final DocumentMapper documentMapper;
    private final CosManager cosManager;

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void cleanup() {
        for (String objectKey : documentMapper.pendingCleanup()) {
            try {
                cosManager.deleteObject(objectKey);
                documentMapper.completeCleanup(objectKey);
            } catch (RuntimeException exception) {
                log.error("清理COS资料失败，对象：{}", objectKey, exception);
            }
        }
    }
}
