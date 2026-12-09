package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 报告草稿及乐观锁，编辑不会覆盖已保存版本。 */
@Data
public class InvestigationReport {
    private String id;
    private Long projectId;
    private String sessionId;
    private Long userId;
    private String title;
    private String contentJson;
    private String sourcesJson;
    private int revision;
    private int savedRevision;
    private int currentVersion;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
