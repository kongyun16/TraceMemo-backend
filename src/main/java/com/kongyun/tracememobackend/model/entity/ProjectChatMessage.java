package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

/** 项目聊天持久化记录。 */
@Data
public class ProjectChatMessage {
    private Long id;

    private String sessionId;

    private String runId;

    private com.kongyun.tracememobackend.model.enums.ChatMessageRoleEnum role;

    private String content;

    private com.kongyun.tracememobackend.model.enums.ChatMessageStatusEnum status;

    private String sourcesJson;

    private java.time.LocalDateTime createTime;
}
