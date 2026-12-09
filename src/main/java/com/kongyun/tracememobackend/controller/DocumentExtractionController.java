package com.kongyun.tracememobackend.controller;

import com.kongyun.tracememobackend.common.*;
import com.kongyun.tracememobackend.model.entity.DocumentExtraction;
import com.kongyun.tracememobackend.service.*;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

/** 提取候选只读写待审核结果，后续审批独立完成。 */
@RestController
@RequestMapping("/document/extraction")
@RequiredArgsConstructor
public class DocumentExtractionController {
    private final DocumentExtractionService documentExtractionService;
    private final UserService userService;

    @PostMapping
    public BaseResponse<DocumentExtraction> extract(
            @RequestBody DeleteRequest body, HttpServletRequest request) {
        return ResultUtils.success(
                documentExtractionService.extract(
                        body.getId(), userService.getLoginUser(request).getId()));
    }

    @GetMapping
    public BaseResponse<DocumentExtraction> get(
            @RequestParam Long documentId, HttpServletRequest request) {
        return ResultUtils.success(
                documentExtractionService.get(
                        documentId, userService.getLoginUser(request).getId()));
    }
}
