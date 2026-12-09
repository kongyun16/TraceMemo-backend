package com.kongyun.tracememobackend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.project.FactReviewRequest;
import com.kongyun.tracememobackend.service.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FactAuditServiceImpl implements FactAuditService {
    private final FactAuditMapper factAuditMapper;
    private final ProjectMapper projectMapper;
    private final DocumentService documentService;
    private final DocumentExtractionService documentExtractionService;
    private final ProjectMemberService projectMemberService;
    private final ObjectMapper objectMapper;

    /** 将已有成功提取结果转换成独立候选，按资料锁保证仅转换一次。 */
    @Override
    @Transactional
    public List<AuditCandidate> candidates(Long documentId, Long userId) {
        SourceDocument document = documentService.get(documentId, userId);
        projectMapper.lockById(document.getProjectId());
        projectMemberService.requireMember(document.getProjectId(), userId);
        List<AuditCandidate> existing = factAuditMapper.candidates(documentId);
        if (!existing.isEmpty()) return existing;
        DocumentExtraction extraction = documentExtractionService.get(documentId, userId);
        if (extraction == null
                || extraction.getStatus() != ExtractionStatusEnum.READY
                || extraction.getResult() == null) return List.of();
        List<SourceParagraph> paragraphs = documentService.paragraphs(documentId, userId);
        int number = 0;
        for (var source : extraction.getResult().getCandidates()) {
            ThrowUtils.throwIf(
                    source.getSubject().length() > 200 || source.getAttribute().length() > 100,
                    ErrorCode.OPERATION_ERROR,
                    "候选主体或属性过长，请修正提取结果");
            AuditCandidate candidate = new AuditCandidate();
            candidate.setProjectId(document.getProjectId());
            candidate.setDocumentId(documentId);
            candidate.setCandidateNumber(++number);
            candidate.setSubject(source.getSubject().strip());
            candidate.setAttribute(source.getAttribute().strip());
            candidate.setFactType(source.getFactType());
            candidate.setValue(source.getValue());
            candidate.setNature(source.getNature());
            // 保存原文快照，源资料后续删除或重新解析时仍能追溯当时依据。
            candidate.setEvidenceJson(
                    json(
                            Map.of(
                                    "documentId",
                                    documentId,
                                    "title",
                                    document.getTitle(),
                                    "evidence",
                                    source.getEvidence(),
                                    "paragraphs",
                                    paragraphs.stream()
                                            .filter(
                                                    paragraph ->
                                                            source.getEvidence().stream()
                                                                    .anyMatch(
                                                                            evidence ->
                                                                                    evidence.getParagraphId()
                                                                                            .equals(
                                                                                                    paragraph
                                                                                                            .getId())))
                                            .toList())));
            factAuditMapper.insertCandidate(candidate);
        }
        return factAuditMapper.candidates(documentId);
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "审核数据序列化失败");
        }
    }

    @Override
    public List<FactItem> facts(Long projectId, Long userId) {
        projectMemberService.requireMember(projectId, userId);
        return factAuditMapper.facts(projectId);
    }

    private FactItem requireFact(Long factId, Long userId) {
        FactItem fact = factAuditMapper.fact(factId);
        ThrowUtils.throwIf(fact == null, ErrorCode.NOT_FOUND_ERROR);
        projectMemberService.requireMember(fact.getProjectId(), userId);
        return fact;
    }

    @Override
    public List<FactVersion> versions(Long factId, Long userId) {
        requireFact(factId, userId);
        return factAuditMapper.versions(factId);
    }

    @Override
    public List<ReviewRecord> reviews(Long factId, Long userId) {
        requireFact(factId, userId);
        return factAuditMapper.reviews(factId);
    }

    /** 项目行锁串行化审核，版本号用于拒绝用户基于过期页面提交的决定。 */
    @Override
    @Transactional
    public void review(FactReviewRequest request, Long userId) {
        ThrowUtils.throwIf(
                request == null
                        || request.getAction() == null
                        || request.getExpectedVersion() == null
                        || request.getExpectedVersion() < 0,
                ErrorCode.PARAMS_ERROR);
        String reason = request.getReason() == null ? "" : request.getReason().strip();
        ThrowUtils.throwIf(
                reason.isEmpty() || reason.length() > 1000,
                ErrorCode.PARAMS_ERROR,
                "请填写1至1000字审核理由");
        AuditCandidate candidate =
                request.getAction() == ReviewActionEnum.REVOKE
                        ? null
                        : factAuditMapper.candidate(request.getCandidateId());
        FactItem fact;
        Long projectId;
        if (request.getAction() == ReviewActionEnum.REVOKE) {
            fact = requireFact(request.getFactId(), userId);
            projectId = fact.getProjectId();
        } else {
            ThrowUtils.throwIf(candidate == null, ErrorCode.NOT_FOUND_ERROR, "候选不存在");
            projectId = candidate.getProjectId();
            fact = null;
        }
        Project project = projectMapper.lockById(projectId);
        projectMemberService.requireManager(projectId, userId);
        ThrowUtils.throwIf(
                project.getStatus() != ProjectStatusEnum.ACTIVE,
                ErrorCode.OPERATION_ERROR,
                "归档项目不可审核");
        if (candidate != null) {
            candidate = factAuditMapper.lockCandidate(candidate.getId());
            ThrowUtils.throwIf(
                    candidate.getStatus() != CandidateStatusEnum.PENDING,
                    ErrorCode.OPERATION_ERROR,
                    "候选已审核，请刷新");
            fact = factAuditMapper.findFact(candidate);
        } else fact = factAuditMapper.lockFact(request.getFactId());
        int before = fact == null ? 0 : fact.getVersion();
        ThrowUtils.throwIf(
                before != request.getExpectedVersion(),
                ErrorCode.OPERATION_ERROR,
                "事实已被其他人修改，请刷新后重新核对");
        if (request.getAction() == ReviewActionEnum.APPROVE) {
            String value =
                    request.getCorrectedValue() == null
                            ? candidate.getValue()
                            : request.getCorrectedValue().strip();
            ThrowUtils.throwIf(
                    value.isBlank() || value.length() > 5000,
                    ErrorCode.PARAMS_ERROR,
                    "确认值应为1至5000字符");
            if (fact == null) {
                fact = new FactItem();
                fact.setProjectId(projectId);
                fact.setSubject(candidate.getSubject());
                fact.setAttribute(candidate.getAttribute());
                fact.setFactType(candidate.getFactType());
                factAuditMapper.insertFact(fact);
            }
            ThrowUtils.throwIf(
                    fact.getCurrentVersionId() != null && value.equals(fact.getValue()),
                    ErrorCode.OPERATION_ERROR,
                    "与当前有效值重复，可驳回重复候选");
            FactVersion version = new FactVersion();
            version.setFactId(fact.getId());
            version.setVersion(before + 1);
            version.setValue(value);
            version.setSourceSnapshot(candidate.getEvidenceJson());
            version.setOperatorId(userId);
            version.setReason(reason);
            factAuditMapper.insertVersion(version);
            fact.setVersion(before + 1);
            fact.setCurrentVersionId(version.getId());
            factAuditMapper.activate(fact);
        }
        if (request.getAction() == ReviewActionEnum.REVOKE) {
            ThrowUtils.throwIf(
                    fact.getCurrentVersionId() == null, ErrorCode.OPERATION_ERROR, "该事实已无生效值");
            fact.setCurrentVersionId(null);
            fact.setVersion(before + 1);
            factAuditMapper.activate(fact);
        }
        if (candidate != null) {
            candidate.setStatus(
                    request.getAction() == ReviewActionEnum.APPROVE
                            ? CandidateStatusEnum.APPROVED
                            : CandidateStatusEnum.REJECTED);
            candidate.setReviewReason(reason);
            candidate.setReviewerId(userId);
            factAuditMapper.reviewCandidate(candidate);
        }
        ReviewRecord record = new ReviewRecord();
        record.setProjectId(projectId);
        record.setFactId(fact == null ? null : fact.getId());
        record.setCandidateId(candidate == null ? null : candidate.getId());
        record.setAction(request.getAction());
        record.setBeforeVersion(before);
        record.setAfterVersion(fact == null ? before : fact.getVersion());
        record.setOperatorId(userId);
        record.setReason(reason);
        factAuditMapper.insertReview(record);
    }
}
