package com.kongyun.tracememobackend.service;

import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.project.ProjectChatRequest;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

public interface ProjectChatService {
    ProjectChatSession session(String sessionId, Long userId);

    ProjectChatSession create(Long projectId, String title, Long userId);

    ProjectChatSession createInvestigation(Long projectId, String title, Long userId);

    List<ProjectChatSession> sessions(Long projectId, Long userId);

    List<ProjectChatSession> investigations(Long projectId, Long userId);

    List<ProjectChatMessage> messages(String sessionId, Long beforeId, Long userId);

    SseEmitter send(ProjectChatRequest request, Long userId);

    void stop(String sessionId, Long userId);
}
