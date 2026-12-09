package com.kongyun.tracememobackend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kongyun.tracememobackend.ai.ProjectMemoryChatServiceFactory;
import com.kongyun.tracememobackend.ai.tools.ProjectInvestigationTools;
import com.kongyun.tracememobackend.ai.tools.ProjectMemoryTools;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.manager.ProjectChatMemory;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.project.ProjectChatRequest;
import com.kongyun.tracememobackend.service.*;

import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.service.TokenStream;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectChatServiceImpl implements ProjectChatService {
    private final ProjectChatMapper projectChatMapper;
    private final ProjectMapper projectMapper;
    private final FactAuditMapper factAuditMapper;
    private final InvestigationMapper investigationMapper;
    private final DocumentMapper documentMapper;
    private final InvestigationReportService investigationReportService;
    private final ProjectMemberService projectMemberService;
    private final ProjectMemoryChatServiceFactory projectMemoryChatServiceFactory;
    private final ProjectChatMemory projectChatMemory;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final ThreadPoolExecutor projectChatExecutor;

    @Override
    public ProjectChatSession create(Long projectId, String title, Long userId) {
        return createSession(projectId, title, userId, ChatModeEnum.MEMORY);
    }

    @Override
    public ProjectChatSession createInvestigation(Long projectId, String title, Long userId) {
        return createSession(projectId, title, userId, ChatModeEnum.INVESTIGATION);
    }

    private ProjectChatSession createSession(
            Long projectId, String title, Long userId, ChatModeEnum mode) {
        projectMemberService.requireMember(projectId, userId);
        String name = title == null || title.isBlank() ? "新的项目对话" : title.strip();
        ProjectChatSession session = new ProjectChatSession();
        session.setId(UUID.randomUUID().toString());
        session.setProjectId(projectId);
        session.setUserId(userId);
        session.setMode(mode);
        session.setTitle(name.substring(0, Math.min(name.length(), 80)));
        projectChatMapper.insertSession(session);
        return projectChatMapper.session(session.getId());
    }

    @Override
    public ProjectChatSession session(String sessionId, Long userId) {
        return requireSession(sessionId, userId);
    }

    private ProjectChatSession requireSession(String sessionId, Long userId) {
        ProjectChatSession session = projectChatMapper.session(sessionId);
        ThrowUtils.throwIf(session == null, ErrorCode.NOT_FOUND_ERROR, "会话不存在");
        ThrowUtils.throwIf(!session.getUserId().equals(userId), ErrorCode.NO_AUTH_ERROR);
        projectMemberService.requireMember(session.getProjectId(), userId);
        return session;
    }

    @Override
    public List<ProjectChatSession> sessions(Long projectId, Long userId) {
        if (projectId != null) projectMemberService.requireMember(projectId, userId);
        return projectChatMapper.sessions(userId, projectId, ChatModeEnum.MEMORY);
    }

    @Override
    public List<ProjectChatSession> investigations(Long projectId, Long userId) {
        projectMemberService.requireMember(projectId, userId);
        return projectChatMapper.sessions(userId, projectId, ChatModeEnum.INVESTIGATION);
    }

    @Override
    public List<ProjectChatMessage> messages(String sessionId, Long beforeId, Long userId) {
        requireSession(sessionId, userId);
        var result = new ArrayList<>(projectChatMapper.messages(sessionId, beforeId));
        Collections.reverse(result);
        return result;
    }

    private ProjectChatMessage message(
            String sessionId,
            String runId,
            ChatMessageRoleEnum role,
            String content,
            ChatMessageStatusEnum status) {
        ProjectChatMessage message = new ProjectChatMessage();
        message.setSessionId(sessionId);
        message.setRunId(runId);
        message.setRole(role);
        message.setContent(content);
        message.setStatus(status);
        return message;
    }

    /** 持久化本轮消息后再启动SSE任务，重复请求不会并行改写同一会话。 */
    @Override
    public SseEmitter send(ProjectChatRequest request, Long userId) {
        ThrowUtils.throwIf(
                request == null
                        || request.getMessage() == null
                        || request.getMessage().isBlank()
                        || request.getMessage().length() > 4000,
                ErrorCode.PARAMS_ERROR,
                "问题应为1至4000字符");
        ProjectChatSession session = requireSession(request.getSessionId(), userId);
        String runId = UUID.randomUUID().toString();
        String question = request.getMessage().strip();
        transactionTemplate.executeWithoutResult(
                transaction -> {
                    projectMapper.lockById(session.getProjectId());
                    projectMemberService.requireMember(session.getProjectId(), userId);
                    ProjectChatSession locked = projectChatMapper.lockSession(session.getId());
                    if (locked.getActiveRun() != null) {
                        ThrowUtils.throwIf(
                                locked.getRunningSince()
                                        .isAfter(LocalDateTime.now().minusMinutes(5)),
                                ErrorCode.OPERATION_ERROR,
                                "本会话正在回答，请先停止或等待完成");
                        ProjectChatMessage expired =
                                message(
                                        session.getId(),
                                        locked.getActiveRun(),
                                        ChatMessageRoleEnum.ASSISTANT,
                                        "上一轮回答超时，请重新提问",
                                        ChatMessageStatusEnum.FAILED);
                        projectChatMapper.complete(expired);
                    }
                    projectChatMapper.claim(session.getId(), runId);
                    projectChatMapper.insertMessage(
                            message(
                                    session.getId(),
                                    runId,
                                    ChatMessageRoleEnum.USER,
                                    question,
                                    ChatMessageStatusEnum.COMPLETED));
                    projectChatMapper.insertMessage(
                            message(
                                    session.getId(),
                                    runId,
                                    ChatMessageRoleEnum.ASSISTANT,
                                    "",
                                    ChatMessageStatusEnum.RUNNING));
                });
        SseEmitter emitter =
                new SseEmitter(session.getMode() == ChatModeEnum.INVESTIGATION ? 270000L : 180000L);
        emitter.onTimeout(
                () -> stopRun(session.getId(), runId, "回答超时，请重试", ChatMessageStatusEnum.FAILED));
        emitter.onError(
                error -> stopRun(session.getId(), runId, "连接已中断", ChatMessageStatusEnum.STOPPED));
        try {
            projectChatExecutor.execute(() -> answer(session, runId, question, userId, emitter));
        } catch (RuntimeException exception) {
            stopRun(session.getId(), runId, "服务繁忙，请重试", ChatMessageStatusEnum.FAILED);
            emitter.completeWithError(exception);
        }
        return emitter;
    }

    private void event(SseEmitter emitter, String event, Object data) throws Exception {
        emitter.send(SseEmitter.event().name(event).data(objectMapper.writeValueAsString(data)));
    }

    private void answer(
            ProjectChatSession session,
            String runId,
            String question,
            Long userId,
            SseEmitter emitter) {
        long startedNanos = System.nanoTime();
        Consumer<String> progress =
                description -> {
                    try {
                        event(emitter, "status", Map.of("message", description));
                    } catch (Exception exception) {
                        throw new IllegalStateException(exception);
                    }
                };
        boolean investigation = session.getMode() == ChatModeEnum.INVESTIGATION;
        ProjectMemoryTools tools =
                investigation
                        ? new ProjectInvestigationTools(
                                session.getProjectId(),
                                userId,
                                session.getId(),
                                runId,
                                factAuditMapper,
                                projectChatMapper,
                                projectMemberService,
                                progress,
                                investigationMapper,
                                documentMapper,
                                investigationReportService)
                        : new ProjectMemoryTools(
                                session.getProjectId(),
                                userId,
                                session.getId(),
                                runId,
                                factAuditMapper,
                                projectChatMapper,
                                projectMemberService,
                                progress);
        tools.onTrace(
                trace -> {
                    try {
                        event(emitter, "tool", trace);
                    } catch (Exception exception) {
                        throw new IllegalStateException(exception);
                    }
                });
        try {
            ProjectChatSession currentSession = requireSession(session.getId(), userId);
            if (!runId.equals(currentSession.getActiveRun())) {
                emitter.complete();
                return;
            }
            event(emitter, "status", Map.of("message", investigation ? "正在规划项目调查" : "正在查询项目记忆"));
            var history = projectChatMemory.history(session.getId());
            TokenStream tokenStream =
                    investigation
                            ? projectMemoryChatServiceFactory
                                    .createInvestigation((ProjectInvestigationTools) tools, history)
                                    .answer(question)
                            : projectMemoryChatServiceFactory
                                    .create(tools, history)
                                    .answer(question);
            CompletableFuture<ChatResponse> completion = new CompletableFuture<>();
            tokenStream
                    .onPartialResponse(
                            part -> {
                                try {
                                    var active = projectChatMapper.session(session.getId());
                                    if (active == null || !runId.equals(active.getActiveRun())) {
                                        completion.completeExceptionally(
                                                new IllegalStateException("本轮已停止"));
                                        return;
                                    }
                                    projectMemberService.requireMember(
                                            session.getProjectId(), userId);
                                    event(emitter, "delta", Map.of("text", part));
                                } catch (Exception exception) {
                                    completion.completeExceptionally(exception);
                                }
                            })
                    .onCompleteResponse(completion::complete)
                    .onError(completion::completeExceptionally)
                    .start();
            ChatResponse response = completion.get(investigation ? 240 : 150, TimeUnit.SECONDS);
            String answerText = response.aiMessage().text();
            ThrowUtils.throwIf(
                    answerText == null || answerText.isBlank(),
                    ErrorCode.OPERATION_ERROR,
                    "模型未返回有效回答");
            // 回答落库前复核工具所用版本；期间发生变更则丢弃本轮流式草稿。
            ProjectChatMessage completed =
                    transactionTemplate.execute(
                            transaction -> {
                                projectMapper.lockById(session.getProjectId());
                                projectMemberService.requireMember(session.getProjectId(), userId);
                                ProjectChatSession locked =
                                        projectChatMapper.lockSession(session.getId());
                                if (!runId.equals(locked.getActiveRun())) return null;
                                List<FactItem> sources = tools.verifiedSources();
                                ProjectChatMessage reply =
                                        message(
                                                session.getId(),
                                                runId,
                                                ChatMessageRoleEnum.ASSISTANT,
                                                answerText,
                                                ChatMessageStatusEnum.COMPLETED);
                                reply.setElapsedMillis(
                                        (System.nanoTime() - startedNanos) / 1_000_000);
                                if (response.tokenUsage() != null) {
                                    reply.setInputTokens(response.tokenUsage().inputTokenCount());
                                    reply.setOutputTokens(response.tokenUsage().outputTokenCount());
                                }
                                try {
                                    reply.setToolEventsJson(
                                            objectMapper.writeValueAsString(tools.traces()));
                                    reply.setSourcesJson(objectMapper.writeValueAsString(sources));
                                } catch (Exception exception) {
                                    throw new IllegalStateException(exception);
                                }
                                projectChatMapper.complete(reply);
                                projectChatMapper.release(session.getId(), runId);
                                return reply;
                            });
            if (completed != null) event(emitter, "answer", completed);
            event(emitter, "done", Map.of());
            emitter.complete();
        } catch (Exception exception) {
            log.error("项目记忆问答失败，会话：{}", session.getId(), exception);
            tools.recordFailure();
            stopRun(
                    session.getId(),
                    runId,
                    failureMessage(exception),
                    ChatMessageStatusEnum.FAILED);
            try {
                ProjectChatMessage diagnostics = new ProjectChatMessage();
                diagnostics.setSessionId(session.getId());
                diagnostics.setRunId(runId);
                diagnostics.setToolEventsJson(objectMapper.writeValueAsString(tools.traces()));
                diagnostics.setElapsedMillis((System.nanoTime() - startedNanos) / 1_000_000);
                projectChatMapper.saveDiagnostics(diagnostics);
            } catch (Exception saveFailure) {
                log.warn("保存工具轨迹失败，会话：{}", session.getId(), saveFailure);
            }
            try {
                event(emitter, "reset", Map.of());
                event(emitter, "business-error", Map.of("message", "回答失败或依据已变化，请重新提问"));
            } catch (Exception ignored) {
                /* 连接已关闭，消息状态已保存。 */
            }
            emitter.complete();
        }
    }

    /** 仅向成员展示可处理的错误原因，供应商响应和连接详情保留在服务端日志。 */
    private String failureMessage(Exception exception) {
        Throwable cause = exception;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        if (exception instanceof java.util.concurrent.TimeoutException
                || cause instanceof java.net.SocketTimeoutException) {
            return "模型回答超时，请稍后重试";
        }
        if (cause instanceof BusinessException) {
            return cause.getMessage();
        }
        return "模型调用或连接失败，请稍后重试；详细原因已记录在服务端日志";
    }

    private void stopRun(
            String sessionId, String runId, String text, ChatMessageStatusEnum status) {
        transactionTemplate.executeWithoutResult(
                transaction -> {
                    ProjectChatSession session = projectChatMapper.lockSession(sessionId);
                    if (session == null || !runId.equals(session.getActiveRun())) return;
                    projectChatMapper.complete(
                            message(sessionId, runId, ChatMessageRoleEnum.ASSISTANT, text, status));
                    projectChatMapper.release(sessionId, runId);
                });
    }

    @Override
    public void stop(String sessionId, Long userId) {
        ProjectChatSession session = requireSession(sessionId, userId);
        if (session.getActiveRun() != null) {
            stopRun(sessionId, session.getActiveRun(), "已停止回答", ChatMessageStatusEnum.STOPPED);
        }
    }
}
