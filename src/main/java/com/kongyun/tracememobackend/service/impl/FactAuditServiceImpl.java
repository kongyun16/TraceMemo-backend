package com.kongyun.tracememobackend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.project.FactReviewRequest;
import com.kongyun.tracememobackend.model.vo.FactMatchVO;
import com.kongyun.tracememobackend.service.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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

    /** 优先展示人工别名与精确匹配，其余同类型事项按名称相似度排序。 */
    @Override
    public List<FactMatchVO> matches(Long candidateId, Long userId) {
        AuditCandidate candidate = factAuditMapper.candidate(candidateId);
        ThrowUtils.throwIf(candidate == null, ErrorCode.NOT_FOUND_ERROR);
        projectMemberService.requireMember(candidate.getProjectId(), userId);
        FactItem alias = factAuditMapper.aliasFact(candidate);
        List<FactMatchVO> result = new ArrayList<>();
        for (FactItem fact : factAuditMapper.facts(candidate.getProjectId())) {
            if (fact.getFactType() != candidate.getFactType()) continue;
            boolean canonical =
                    fact.getSubject().equals(candidate.getSubject())
                            && fact.getAttribute().equals(candidate.getAttribute());
            boolean knownAlias = alias != null && alias.getId().equals(fact.getId());
            FactMatchVO match = new FactMatchVO();
            match.setFact(fact);
            match.setExact(canonical || knownAlias);
            match.setScore(
                    match.isExact()
                            ? 100
                            : (int)
                                    (similarity(candidate.getSubject(), fact.getSubject()) * 70
                                            + similarity(
                                                            candidate.getAttribute(),
                                                            fact.getAttribute())
                                                    * 30));
            match.setReason(
                    knownAlias
                            ? "人工已确认的名称别名"
                            : canonical
                                    ? "主体与属性完全一致"
                                    : match.getScore() > 25 ? "名称相近，请核对是否同一事项" : "同类型事项，可手动选择");
            result.add(match);
        }
        result.sort(Comparator.comparingInt(FactMatchVO::getScore).reversed());
        return result;
    }

    /** 仅消除空白和标点并比较相邻字符，保留上线、测试等语义差异供人工核对。 */
    private double similarity(String first, String second) {
        String left = first.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}\\s]", "");
        String right = second.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}\\s]", "");
        if (left.equals(right)) return 1;
        if (left.isEmpty() || right.isEmpty()) return 0;
        Set<String> leftParts = new HashSet<>();
        Set<String> rightParts = new HashSet<>();
        for (int index = 0; index < left.length() - 1; index++)
            leftParts.add(left.substring(index, index + 2));
        for (int index = 0; index < right.length() - 1; index++)
            rightParts.add(right.substring(index, index + 2));
        if (leftParts.isEmpty() || rightParts.isEmpty()) return 0;
        Set<String> shared = new HashSet<>(leftParts);
        shared.retainAll(rightParts);
        return 2.0 * shared.size() / (leftParts.size() + rightParts.size());
    }

    private FactItem resolveFact(AuditCandidate candidate, FactReviewRequest request) {
        FactItem resolved = factAuditMapper.findFact(candidate);
        if (resolved == null) resolved = factAuditMapper.lockAliasFact(candidate);
        if (request.getMatchMode() == FactMatchModeEnum.NEW) {
            ThrowUtils.throwIf(resolved != null, ErrorCode.OPERATION_ERROR, "该名称已有事项或别名，请选择更新已有事项");
            return null;
        }
        if (request.getMatchMode() == FactMatchModeEnum.EXISTING) {
            FactItem target = factAuditMapper.lockFact(request.getFactId());
            ThrowUtils.throwIf(
                    target == null
                            || !target.getProjectId().equals(candidate.getProjectId())
                            || target.getFactType() != candidate.getFactType(),
                    ErrorCode.PARAMS_ERROR,
                    "只能关联当前项目内相同类型的事项");
            ThrowUtils.throwIf(
                    resolved != null && !resolved.getId().equals(target.getId()),
                    ErrorCode.OPERATION_ERROR,
                    "该名称已属于其他事项，请核对已有映射");
            return target;
        }
        return resolved;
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
            fact = resolveFact(candidate, request);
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
            boolean sameName =
                    fact.getSubject().equals(candidate.getSubject())
                            && fact.getAttribute().equals(candidate.getAttribute());
            if (!sameName && factAuditMapper.lockAliasFact(candidate) == null) {
                factAuditMapper.insertAlias(candidate, fact.getId(), userId);
            }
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
