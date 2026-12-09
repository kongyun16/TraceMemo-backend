package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

/** 项目聊天持久化记录。 */
@Data
public class ProjectChatSession {
    private String id;

    private Long projectId;

    private Long userId;

    private String title;

    private String activeRun;

    private java.time.LocalDateTime runningSince;

    private java.time.LocalDateTime createTime;

    private java.time.LocalDateTime updateTime;
}
