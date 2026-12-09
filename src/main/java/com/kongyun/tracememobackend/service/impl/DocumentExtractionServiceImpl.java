package com.kongyun.tracememobackend.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kongyun.tracememobackend.ai.AiDocumentReviewService;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.service.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentExtractionServiceImpl implements DocumentExtractionService {
    private final DocumentService documentService;
    private final ProjectMemberService projectMemberService;
    private final ProjectMapper projectMapper;
    private final DocumentMapper documentMapper;
    private final DocumentExtractionMapper documentExtractionMapper;
    private final AiDocumentReviewService aiDocumentReviewService;
    private final FactCandidateValidator factCandidateValidator;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    /** 用短事务抢占任务，调用模型期间释放数据库锁。 */
    @Override
    public DocumentExtraction extract(Long documentId, Long userId) {
        get(documentId, userId);
        String attemptId = UUID.randomUUID().toString();
        SourceDocument document = documentService.get(documentId, userId);
        List<SourceParagraph> paragraphs =
                transactionTemplate.execute(
                        transaction -> {
                            Project project = projectMapper.lockById(document.getProjectId());
                            projectMemberService.requireManager(document.getProjectId(), userId);
                            ThrowUtils.throwIf(
                                    project.getStatus() != ProjectStatusEnum.ACTIVE,
                                    ErrorCode.OPERATION_ERROR,
                                    "归档项目不可提取");
                            SourceDocument lockedDocument = documentMapper.lockById(documentId);
                            ThrowUtils.throwIf(lockedDocument == null, ErrorCode.NOT_FOUND_ERROR);
                            ThrowUtils.throwIf(
                                    lockedDocument.getStatus() != DocumentStatusEnum.READY,
                                    ErrorCode.OPERATION_ERROR,
                                    "请先完成资料解析");
                            DocumentExtraction existing = documentExtractionMapper.find(documentId);
                            if (existing != null
                                    && existing.getStatus() == ExtractionStatusEnum.READY) {
                                return null;
                            }
                            ThrowUtils.throwIf(
                                    existing != null
                                            && existing.getStatus() == ExtractionStatusEnum.RUNNING
                                            && existing.getUpdateTime()
                                                    .isAfter(LocalDateTime.now().minusMinutes(5)),
                                    ErrorCode.OPERATION_ERROR,
                                    "资料正在提取，请稍后查看");
                            List<SourceParagraph> source = documentMapper.paragraphs(documentId);
                            int length =
                                    source.stream()
                                            .mapToInt(item -> item.getContent().length())
                                            .sum();
                            ThrowUtils.throwIf(
                                    source.isEmpty() || length > 20000,
                                    ErrorCode.PARAMS_ERROR,
                                    "当前支持提取正文不超过20000字符的资料");
                            if (existing == null)
                                documentExtractionMapper.insert(documentId, userId, attemptId);
                            else documentExtractionMapper.claimRetry(documentId, userId, attemptId);
                            return source;
                        });
        if (paragraphs == null) return get(documentId, userId);

        DocumentExtraction completed = new DocumentExtraction();
        completed.setDocumentId(documentId);
        completed.setAttemptId(attemptId);
        try {
            String input =
                    objectMapper.writeValueAsString(
                            Map.of(
                                    "documentId",
                                    documentId,
                                    "title",
                                    document.getTitle(),
                                    "paragraphs",
                                    paragraphs.stream()
                                            .map(
                                                    item ->
                                                            Map.of(
                                                                    "paragraphId",
                                                                    item.getId(),
                                                                    "text",
                                                                    item.getContent()))
                                            .toList()));
            var result = aiDocumentReviewService.reviewDocument(input);
            factCandidateValidator.validate(result, paragraphs);
            completed.setResultJson(objectMapper.writeValueAsString(result));
            completed.setStatus(ExtractionStatusEnum.READY);
        } catch (Exception exception) {
            log.error("资料候选提取失败，资料ID：{}", documentId, exception);
            completed.setStatus(ExtractionStatusEnum.FAILED);
            completed.setFailureReason("模型提取或原文校验失败，请重试");
        }
        // 校验源段落仍存在，避免提取期间重新解析后保存过期引用。
        transactionTemplate.executeWithoutResult(
                transaction -> {
                    projectMapper.lockById(document.getProjectId());
                    SourceDocument latest = documentMapper.lockById(documentId);
                    if (latest == null) return;
                    var current = documentMapper.paragraphs(documentId);
                    if (!current.equals(paragraphs)) {
                        completed.setStatus(ExtractionStatusEnum.FAILED);
                        completed.setResultJson(null);
                        completed.setFailureReason("原文已重新解析，请重新提取");
                    }
                    documentExtractionMapper.complete(completed);
                });
        return get(documentId, userId);
    }

    @Override
    public DocumentExtraction get(Long documentId, Long userId) {
        documentService.get(documentId, userId);
        DocumentExtraction extraction = documentExtractionMapper.find(documentId);
        if (extraction != null && extraction.getResultJson() != null) {
            try {
                extraction.setResult(
                        objectMapper.readValue(
                                extraction.getResultJson(),
                                com.kongyun.tracememobackend.ai.model.ReviewResult.class));
            } catch (JsonProcessingException exception) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "提取记录读取失败");
            }
        }
        if (extraction != null
                && extraction.getStatus() == ExtractionStatusEnum.RUNNING
                && extraction.getUpdateTime().isBefore(LocalDateTime.now().minusMinutes(5))) {
            extraction.setStatus(ExtractionStatusEnum.FAILED);
            extraction.setFailureReason("提取超时或服务中断，可重新提取");
        }
        if (extraction != null && extraction.getResult() != null) {
            try {
                factCandidateValidator.validate(
                        extraction.getResult(), documentMapper.paragraphs(documentId));
            } catch (IllegalArgumentException exception) {
                extraction.setStatus(ExtractionStatusEnum.FAILED);
                extraction.setResultJson(null);
                extraction.setResult(null);
                extraction.setFailureReason("原文已变化，请重新提取");
                documentExtractionMapper.complete(extraction);
            }
        }
        return extraction;
    }
}
