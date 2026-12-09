package com.kongyun.tracememobackend.model.entity;

import com.kongyun.tracememobackend.model.enums.ChatModeEnum;

import lombok.Data;

/** 项目聊天持久化记录。 */
@Data
public class ProjectChatSession {
    private String id;

    private Long projectId;

    private Long userId;

    private String title;

    /** 调查与普通问答使用独立历史。 */
    private ChatModeEnum mode;

    private String activeRun;

    private java.time.LocalDateTime runningSince;

    private java.time.LocalDateTime createTime;

    private java.time.LocalDateTime updateTime;
}
