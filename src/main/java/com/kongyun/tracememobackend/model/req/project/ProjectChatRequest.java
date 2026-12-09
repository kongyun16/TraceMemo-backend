package com.kongyun.tracememobackend.model.req.project;

import lombok.Data;

/** 同一会话同时只允许一轮回答。 */
@Data
public class ProjectChatRequest {
    private String sessionId;
    private String message;
}
