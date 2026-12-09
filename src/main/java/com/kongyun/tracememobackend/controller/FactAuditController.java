package com.kongyun.tracememobackend.controller;

import com.kongyun.tracememobackend.common.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.project.FactReviewRequest;
import com.kongyun.tracememobackend.service.*;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 候选审核、当前有效值及变更追溯接口。 */
@RestController
@RequestMapping("/fact")
@RequiredArgsConstructor
public class FactAuditController {
    private final FactAuditService factAuditService;
    private final UserService userService;

    @GetMapping("/candidates")
    public BaseResponse<List<AuditCandidate>> candidates(
            @RequestParam Long documentId, HttpServletRequest request) {
        return ResultUtils.success(
                factAuditService.candidates(documentId, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/matches")
    public BaseResponse<List<com.kongyun.tracememobackend.model.vo.FactMatchVO>> matches(
            @RequestParam Long candidateId, HttpServletRequest request) {
        return ResultUtils.success(
                factAuditService.matches(candidateId, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/list")
    public BaseResponse<List<FactItem>> facts(
            @RequestParam Long projectId, HttpServletRequest request) {
        return ResultUtils.success(
                factAuditService.facts(projectId, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/versions")
    public BaseResponse<List<FactVersion>> versions(
            @RequestParam Long factId, HttpServletRequest request) {
        return ResultUtils.success(
                factAuditService.versions(factId, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/reviews")
    public BaseResponse<List<ReviewRecord>> reviews(
            @RequestParam Long factId, HttpServletRequest request) {
        return ResultUtils.success(
                factAuditService.reviews(factId, userService.getLoginUser(request).getId()));
    }

    @PostMapping("/review")
    public BaseResponse<Boolean> review(
            @RequestBody FactReviewRequest body, HttpServletRequest request) {
        factAuditService.review(body, userService.getLoginUser(request).getId());
        return ResultUtils.success(true);
    }
}
