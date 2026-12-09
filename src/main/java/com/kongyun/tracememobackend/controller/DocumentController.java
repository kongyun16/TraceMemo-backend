package com.kongyun.tracememobackend.controller;

import com.kongyun.tracememobackend.common.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.project.DocumentTextRequest;
import com.kongyun.tracememobackend.service.*;

import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** 项目资料导入、查询与维护接口。 */
@RestController
@RequestMapping("/document")
@RequiredArgsConstructor
@Tag(name = "document-controller", description = "项目资料管理")
public class DocumentController {
    private final DocumentService documentService;

    private final UserService userService;

    /** 上传资料文件，保存原文并生成可定位的段落。 */
    @PostMapping("/upload")
    public BaseResponse<Long> upload(
            @RequestParam Long projectId,
            @RequestParam MultipartFile file,
            HttpServletRequest request)
            throws java.io.IOException {
        Long userId = userService.getLoginUser(request).getId();
        String fileName = Optional.ofNullable(file.getOriginalFilename()).orElse("");
        String fileType =
                fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return ResultUtils.success(
                documentService.importDocument(
                        projectId, fileName, fileType, file.getBytes(), userId));
    }

    /** 将粘贴的正文按UTF-8文本资料导入。 */
    @PostMapping("/text")
    public BaseResponse<Long> importText(
            @RequestBody DocumentTextRequest body, HttpServletRequest request) {
        return ResultUtils.success(
                documentService.importDocument(
                        body.getProjectId(),
                        body.getTitle(),
                        "txt",
                        Optional.ofNullable(body.getText())
                                .orElse("")
                                .getBytes(StandardCharsets.UTF_8),
                        userService.getLoginUser(request).getId()));
    }

    /** 返回重复导入信息，前端可以直接打开已存在的资料。 */
    @PostMapping("/import/upload")
    public BaseResponse<com.kongyun.tracememobackend.model.vo.DocumentImportVO> importUpload(
            @RequestParam Long projectId,
            @RequestParam MultipartFile file,
            @RequestParam(required = false) Long previousDocumentId,
            @RequestParam(required = false) String revisionReason,
            HttpServletRequest request)
            throws java.io.IOException {
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("");
        String type = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return ResultUtils.success(
                documentService.importSource(
                        projectId,
                        name,
                        type,
                        file.getBytes(),
                        previousDocumentId,
                        revisionReason,
                        userService.getLoginUser(request).getId()));
    }

    @PostMapping("/import/text")
    public BaseResponse<com.kongyun.tracememobackend.model.vo.DocumentImportVO> importSourceText(
            @RequestBody DocumentTextRequest body, HttpServletRequest request) {
        return ResultUtils.success(
                documentService.importSource(
                        body.getProjectId(),
                        body.getTitle(),
                        "txt",
                        Optional.ofNullable(body.getText())
                                .orElse("")
                                .getBytes(StandardCharsets.UTF_8),
                        body.getPreviousDocumentId(),
                        body.getRevisionReason(),
                        userService.getLoginUser(request).getId()));
    }

    @GetMapping("/revisions")
    public BaseResponse<List<SourceDocument>> revisions(
            @RequestParam Long documentId, HttpServletRequest request) {
        return ResultUtils.success(
                documentService.revisions(documentId, userService.getLoginUser(request).getId()));
    }

    /** 按项目和资料名称分页查询，访问权限由资料服务校验。 */
    @GetMapping("/list")
    public BaseResponse<Page<SourceDocument>> list(
            @RequestParam Long projectId,
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize,
            HttpServletRequest request) {
        return ResultUtils.success(
                documentService.list(
                        projectId,
                        keyword,
                        pageNum,
                        pageSize,
                        userService.getLoginUser(request).getId()));
    }

    /** 获取资料基本信息。 */
    @GetMapping("/get")
    public BaseResponse<SourceDocument> get(@RequestParam Long id, HttpServletRequest request) {
        return ResultUtils.success(
                documentService.get(id, userService.getLoginUser(request).getId()));
    }

    /** 按原文顺序查询资料段落。 */
    @GetMapping("/paragraphs")
    public BaseResponse<List<SourceParagraph>> paragraphs(
            @RequestParam Long id, HttpServletRequest request) {
        return ResultUtils.success(
                documentService.paragraphs(id, userService.getLoginUser(request).getId()));
    }

    /** 重新读取原始资料并执行解析。 */
    @PostMapping("/retry")
    public BaseResponse<Boolean> retry(
            @RequestBody DeleteRequest body, HttpServletRequest request) {
        documentService.retry(body.getId(), userService.getLoginUser(request).getId());
        return ResultUtils.success(true);
    }

    /** 删除资料记录，并安排清理对应的COS对象。 */
    @PostMapping("/delete")
    public BaseResponse<Boolean> delete(
            @RequestBody DeleteRequest body, HttpServletRequest request) {
        documentService.delete(body.getId(), userService.getLoginUser(request).getId());
        return ResultUtils.success(true);
    }
}
