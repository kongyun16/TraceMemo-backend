package com.kongyun.tracememobackend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kongyun.tracememobackend.ai.ProjectQuestionService;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.manager.ProjectChatMemory;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.project.ProjectChatRequest;
import com.kongyun.tracememobackend.service.*;

import dev.langchain4j.data.message.ChatMessageSerializer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectChatServiceImpl implements ProjectChatService {
    private final ProjectChatMapper projectChatMapper;
    private final ProjectMapper projectMapper;
    private final FactAuditMapper factAuditMapper;
    private final ProjectMemberService projectMemberService;
    private final ProjectQuestionService projectQuestionService;
    private final ProjectChatMemory projectChatMemory;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final ThreadPoolTaskExecutor projectChatExecutor;

    @Override
    public ProjectChatSession create(Long projectId, String title, Long userId) {
        projectMemberService.requireMember(projectId, userId);
        String name = title == null || title.isBlank() ? "新的项目对话" : title.strip();
        ProjectChatSession session = new ProjectChatSession();
        session.setId(UUID.randomUUID().toString());
        session.setProjectId(projectId);
        session.setUserId(userId);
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
        return projectChatMapper.sessions(userId, projectId);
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
        SseEmitter emitter = new SseEmitter(180000L);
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
        try {
            event(emitter, "status", Map.of("message", "正在查询项目记忆"));
            var catalog = factAuditMapper.facts(session.getProjectId());
            ThrowUtils.throwIf(catalog.size() > 500, ErrorCode.OPERATION_ERROR, "项目事项较多，请缩小查询范围");
            List<Long> ids = List.of();
            boolean ambiguous = false;
            if (!catalog.isEmpty()) {
                String input =
                        objectMapper.writeValueAsString(
                                Map.of(
                                        "question", question,
                                        "history",
                                                ChatMessageSerializer.messagesToJson(
                                                        projectChatMemory.history(session.getId())),
                                        "catalog",
                                                catalog.stream()
                                                        .map(
                                                                fact ->
                                                                        Map.of(
                                                                                "id",
                                                                                fact.getId(),
                                                                                "subject",
                                                                                fact.getSubject(),
                                                                                "attribute",
                                                                                fact.getAttribute(),
                                                                                "factType",
                                                                                fact.getFactType()))
                                                        .toList()));
                var matched = projectQuestionService.match(input);
                ThrowUtils.throwIf(
                        matched == null
                                || matched.getFactIds() == null
                                || matched.getFactIds().size() > 10,
                        ErrorCode.OPERATION_ERROR,
                        "问题定位结果无效");
                ids = matched.getFactIds().stream().distinct().toList();
                Set<Long> allowed = new HashSet<>(catalog.stream().map(FactItem::getId).toList());
                ThrowUtils.throwIf(
                        !allowed.containsAll(ids), ErrorCode.OPERATION_ERROR, "问题定位引用了无效事项");
                ambiguous = matched.isAmbiguous();
            }
            final List<Long> chosenIds = ids;
            final boolean needsClarification = ambiguous;
            // 模型只定位事项。发送答案前重新读取有效值，审核变更和回答落库共用项目锁。
            ProjectChatMessage completed =
                    transactionTemplate.execute(
                            transaction -> {
                                projectMapper.lockById(session.getProjectId());
                                projectMemberService.requireMember(session.getProjectId(), userId);
                                ProjectChatSession locked =
                                        projectChatMapper.lockSession(session.getId());
                                if (!runId.equals(locked.getActiveRun())) return null;
                                List<FactItem> selected =
                                        factAuditMapper.facts(session.getProjectId()).stream()
                                                .filter(fact -> chosenIds.contains(fact.getId()))
                                                .toList();
                                String text;
                                List<FactItem> sources = new ArrayList<>();
                                String projectName =
                                        projectMapper
                                                .findById(session.getProjectId())
                                                .getProjectName();
                                if (needsClarification) {
                                    text =
                                            "请明确要查询的对象或属性："
                                                    + String.join(
                                                            "；",
                                                            selected.stream()
                                                                    .map(
                                                                            fact ->
                                                                                    fact
                                                                                                    .getSubject()
                                                                                            + "／"
                                                                                            + fact
                                                                                                    .getAttribute())
                                                                    .toList());
                                } else if (selected.isEmpty()) {
                                    text = projectName + "：暂无已确认记录。请明确项目对象及需要查询的负责人、交付日期或客户偏好。";
                                } else {
                                    List<String> lines = new ArrayList<>();
                                    for (FactItem fact : selected) {
                                        lines.add(
                                                fact.getSubject()
                                                        + "／"
                                                        + fact.getAttribute()
                                                        + "："
                                                        + (fact.getCurrentVersionId() == null
                                                                ? "暂无已确认记录"
                                                                : fact.getValue()));
                                        if (fact.getCurrentVersionId() != null) sources.add(fact);
                                    }
                                    text =
                                            projectName
                                                    + (char) 10
                                                    + String.join(String.valueOf((char) 10), lines);
                                }
                                ProjectChatMessage reply =
                                        message(
                                                session.getId(),
                                                runId,
                                                ChatMessageRoleEnum.ASSISTANT,
                                                text,
                                                ChatMessageStatusEnum.COMPLETED);
                                try {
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
            stopRun(session.getId(), runId, "回答失败，请稍后重试", ChatMessageStatusEnum.FAILED);
            try {
                event(emitter, "business-error", Map.of("message", "回答失败，请稍后重试"));
            } catch (Exception ignored) {
                /* 连接已关闭，消息状态已保存。 */
            }
            emitter.complete();
        }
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
