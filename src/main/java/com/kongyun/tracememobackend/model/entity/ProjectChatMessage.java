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

    /** 工具执行轨迹，可随历史消息恢复。 */
    private String toolEventsJson;

    /** 本轮处理耗时，单位毫秒。 */
    private Long elapsedMillis;

    /** 模型报告的Token用量，未提供时为空。 */
    private Integer inputTokens;

    private Integer outputTokens;

    private java.time.LocalDateTime createTime;
}
