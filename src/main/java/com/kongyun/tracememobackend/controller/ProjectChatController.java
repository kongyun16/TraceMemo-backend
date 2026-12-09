package com.kongyun.tracememobackend.controller;

import com.kongyun.tracememobackend.common.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.project.ProjectChatRequest;
import com.kongyun.tracememobackend.service.*;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
public class ProjectChatController {
    private final ProjectChatService projectChatService;
    private final UserService userService;

    public record CreateSessionRequest(Long projectId, String title) {}

    public record StopRequest(String sessionId) {}

    @PostMapping("/session")
    public BaseResponse<ProjectChatSession> create(
            @RequestBody CreateSessionRequest body, HttpServletRequest request) {
        return ResultUtils.success(
                projectChatService.create(
                        body.projectId(), body.title(), userService.getLoginUser(request).getId()));
    }

    @GetMapping("/session")
    public BaseResponse<ProjectChatSession> session(
            @RequestParam String sessionId, HttpServletRequest request) {
        return ResultUtils.success(
                projectChatService.session(sessionId, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/sessions")
    public BaseResponse<List<ProjectChatSession>> sessions(
            @RequestParam(required = false) Long projectId, HttpServletRequest request) {
        return ResultUtils.success(
                projectChatService.sessions(projectId, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/messages")
    public BaseResponse<List<ProjectChatMessage>> messages(
            @RequestParam String sessionId,
            @RequestParam(required = false) Long beforeId,
            HttpServletRequest request) {
        return ResultUtils.success(
                projectChatService.messages(
                        sessionId, beforeId, userService.getLoginUser(request).getId()));
    }

    @PostMapping(value = "/send", produces = "text/event-stream")
    public SseEmitter send(@RequestBody ProjectChatRequest body, HttpServletRequest request) {
        return projectChatService.send(body, userService.getLoginUser(request).getId());
    }

    @PostMapping("/stop")
    public BaseResponse<Boolean> stop(@RequestBody StopRequest body, HttpServletRequest request) {
        projectChatService.stop(body.sessionId(), userService.getLoginUser(request).getId());
        return ResultUtils.success(true);
    }
}
