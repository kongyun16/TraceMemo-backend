package com.kongyun.tracememobackend.controller;

import com.kongyun.tracememobackend.common.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.investigation.InvestigationReportContent;
import com.kongyun.tracememobackend.service.*;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 调查会话与报告产物，不提供事实或原始资料写入接口。 */
@RestController
@RequestMapping("/investigation")
@RequiredArgsConstructor
public class InvestigationController {
    private final ProjectChatService projectChatService;
    private final InvestigationReportService investigationReportService;
    private final UserService userService;

    public record CreateRequest(Long projectId, String title) {}

    public record UpdateRequest(
            String reportId, int expectedRevision, InvestigationReportContent content) {}

    public record SaveRequest(String reportId, int expectedRevision) {}

    @PostMapping("/session")
    public BaseResponse<ProjectChatSession> create(
            @RequestBody CreateRequest body, HttpServletRequest request) {
        return ResultUtils.success(
                projectChatService.createInvestigation(
                        body.projectId(), body.title(), userService.getLoginUser(request).getId()));
    }

    @GetMapping("/sessions")
    public BaseResponse<List<ProjectChatSession>> sessions(
            @RequestParam Long projectId, HttpServletRequest request) {
        return ResultUtils.success(
                projectChatService.investigations(
                        projectId, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/reports")
    public BaseResponse<List<InvestigationReport>> list(
            @RequestParam Long projectId,
            @RequestParam(required = false) String sessionId,
            @RequestParam(defaultValue = "1") int page,
            HttpServletRequest request) {
        return ResultUtils.success(
                investigationReportService.list(
                        projectId, sessionId, page, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/report")
    public BaseResponse<InvestigationReport> get(
            @RequestParam String reportId, HttpServletRequest request) {
        return ResultUtils.success(
                investigationReportService.get(
                        reportId, userService.getLoginUser(request).getId()));
    }

    @PostMapping("/report/update")
    public BaseResponse<InvestigationReport> update(
            @RequestBody UpdateRequest body, HttpServletRequest request) {
        return ResultUtils.success(
                investigationReportService.update(
                        body.reportId(),
                        body.expectedRevision(),
                        body.content(),
                        null,
                        null,
                        userService.getLoginUser(request).getId()));
    }

    @PostMapping("/report/save-version")
    public BaseResponse<InvestigationReport> save(
            @RequestBody SaveRequest body, HttpServletRequest request) {
        return ResultUtils.success(
                investigationReportService.saveVersion(
                        body.reportId(),
                        body.expectedRevision(),
                        null,
                        userService.getLoginUser(request).getId()));
    }

    @GetMapping("/report/versions")
    public BaseResponse<List<InvestigationReportVersion>> versions(
            @RequestParam String reportId,
            @RequestParam(defaultValue = "1") int page,
            HttpServletRequest request) {
        return ResultUtils.success(
                investigationReportService.versions(
                        reportId, page, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/report/version")
    public BaseResponse<InvestigationReportVersion> version(
            @RequestParam String reportId, @RequestParam int version, HttpServletRequest request) {
        return ResultUtils.success(
                investigationReportService.version(
                        reportId, version, userService.getLoginUser(request).getId()));
    }
}
