package com.kongyun.tracememobackend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.investigation.InvestigationReportContent;
import com.kongyun.tracememobackend.model.vo.InvestigationCitation;
import com.kongyun.tracememobackend.service.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class InvestigationReportServiceImpl implements InvestigationReportService {
    private final InvestigationMapper investigationMapper;
    private final ProjectMapper projectMapper;
    private final ProjectChatMapper projectChatMapper;
    private final ProjectMemberService projectMemberService;
    private final ObjectMapper objectMapper;

    @Override
    public InvestigationReport get(String id, Long userId) {
        InvestigationReport report = investigationMapper.report(id);
        ThrowUtils.throwIf(report == null, ErrorCode.NOT_FOUND_ERROR, "调查报告不存在");
        projectMemberService.requireMember(report.getProjectId(), userId);
        return report;
    }

    @Override
    public List<InvestigationReport> list(Long projectId, String sessionId, int page, Long userId) {
        projectMemberService.requireMember(projectId, userId);
        checkPage(page);
        return investigationMapper.reports(projectId, sessionId, (page - 1) * 20);
    }

    @Override
    public List<InvestigationReportVersion> versions(String id, int page, Long userId) {
        get(id, userId);
        checkPage(page);
        return investigationMapper.versions(id, (page - 1) * 20);
    }

    @Override
    public InvestigationReportVersion version(String id, int version, Long userId) {
        get(id, userId);
        InvestigationReportVersion result = investigationMapper.version(id, version);
        ThrowUtils.throwIf(result == null, ErrorCode.NOT_FOUND_ERROR, "报告版本不存在");
        return result;
    }

    private void checkPage(int page) {
        ThrowUtils.throwIf(page < 1 || page > 10000, ErrorCode.PARAMS_ERROR, "页码超出范围");
    }

    /** 锁顺序为项目、会话、报告；停止后的模型回调不能继续写入。 */
    private ProjectChatSession lockWritableSession(String sessionId, String runId, Long userId) {
        ProjectChatSession session = projectChatMapper.session(sessionId);
        ThrowUtils.throwIf(session == null, ErrorCode.NOT_FOUND_ERROR, "调查会话不存在");
        Project project = projectMapper.lockById(session.getProjectId());
        projectMemberService.requireMember(session.getProjectId(), userId);
        ThrowUtils.throwIf(
                project == null || project.getStatus() != ProjectStatusEnum.ACTIVE,
                ErrorCode.OPERATION_ERROR,
                "归档项目只可查看报告");
        session = projectChatMapper.lockSession(sessionId);
        ThrowUtils.throwIf(
                !session.getUserId().equals(userId)
                        || session.getMode() != ChatModeEnum.INVESTIGATION,
                ErrorCode.NO_AUTH_ERROR,
                "无权修改此调查报告");
        if (runId == null) {
            ThrowUtils.throwIf(
                    session.getActiveRun() != null, ErrorCode.OPERATION_ERROR, "请等待调查完成或停止后再编辑");
        } else {
            ThrowUtils.throwIf(
                    !runId.equals(session.getActiveRun()),
                    ErrorCode.OPERATION_ERROR,
                    "调查已停止，不能写入报告");
        }
        return session;
    }

    private InvestigationReport lockEditable(String id, int revision, String runId, Long userId) {
        InvestigationReport report = get(id, userId);
        lockWritableSession(report.getSessionId(), runId, userId);
        report = investigationMapper.lockReport(id);
        ThrowUtils.throwIf(
                !report.getUserId().equals(userId), ErrorCode.NO_AUTH_ERROR, "仅报告创建者可编辑");
        ThrowUtils.throwIf(
                report.getRevision() != revision, ErrorCode.OPERATION_ERROR, "报告已更新，请刷新后再修改");
        return report;
    }

    /** 校验项目归属、原文存在及AI实际读取情况，不接受模型编造引用。 */
    private List<InvestigationCitation> validate(
            Long projectId, InvestigationReportContent content, Map<Long, String> readParagraphs) {
        ThrowUtils.throwIf(content == null, ErrorCode.PARAMS_ERROR, "报告正文不能为空");
        checkText(content.getTitle(), 200, "标题");
        checkText(content.getSummary(), 3000, "摘要");
        ThrowUtils.throwIf(
                content.getConclusions() == null
                        || content.getConflicts() == null
                        || content.getGaps() == null
                        || content.getSuggestions() == null,
                ErrorCode.PARAMS_ERROR,
                "报告必须包含结论、矛盾、信息缺口与建议，可使用空列表");
        ThrowUtils.throwIf(
                content.getConclusions().size() + content.getConflicts().size() > 40
                        || content.getGaps().size() > 20
                        || content.getSuggestions().size() > 20,
                ErrorCode.PARAMS_ERROR,
                "报告条目过多");
        ThrowUtils.throwIf(
                json(content).length() > 40000, ErrorCode.PARAMS_ERROR, "报告正文过长，请压缩到40000字符以内");
        Set<Long> ids = new LinkedHashSet<>();
        for (var finding : content.getConclusions()) validateFinding(finding, 1, ids);
        for (var finding : content.getConflicts()) validateFinding(finding, 2, ids);
        content.getGaps().forEach(text -> checkText(text, 1500, "信息缺口"));
        content.getSuggestions().forEach(text -> checkText(text, 1500, "建议"));
        ThrowUtils.throwIf(ids.size() > 40, ErrorCode.PARAMS_ERROR, "一次报告最多引用40段原文");
        List<InvestigationCitation> citations = new ArrayList<>();
        for (Long paragraphId : ids) {
            InvestigationCitation citation = investigationMapper.citation(projectId, paragraphId);
            ThrowUtils.throwIf(citation == null, ErrorCode.PARAMS_ERROR, "引用段落不存在或不属于当前项目");
            if (readParagraphs != null) {
                ThrowUtils.throwIf(
                        !Objects.equals(readParagraphs.get(paragraphId), citation.content()),
                        ErrorCode.OPERATION_ERROR,
                        "引用必须来自本轮已读取且未变化的段落，请先读取原文");
            }
            citations.add(citation);
        }
        return citations;
    }

    private void validateFinding(
            InvestigationReportContent.Finding finding, int minSources, Set<Long> ids) {
        ThrowUtils.throwIf(finding == null, ErrorCode.PARAMS_ERROR, "分析条目不能为空");
        checkText(finding.getText(), 3000, "分析条目");
        var sources = finding.getParagraphIds();
        ThrowUtils.throwIf(
                sources == null
                        || sources.stream().anyMatch(Objects::isNull)
                        || new HashSet<>(sources).size() < minSources
                        || sources.size() > 10,
                ErrorCode.PARAMS_ERROR,
                "结论至少引用1段，矛盾至少引用2段原文");
        ids.addAll(sources);
    }

    private void checkText(String text, int max, String name) {
        ThrowUtils.throwIf(
                text == null || text.isBlank() || text.length() > max,
                ErrorCode.PARAMS_ERROR,
                name + "不能为空且不能超过" + max + "字");
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException("报告序列化失败", exception);
        }
    }

    @Override
    @Transactional
    public InvestigationReport create(
            String sessionId,
            String runId,
            InvestigationReportContent content,
            Map<Long, String> readParagraphs,
            Long userId) {
        ProjectChatSession session = lockWritableSession(sessionId, runId, userId);
        InvestigationReport report = new InvestigationReport();
        report.setId(UUID.randomUUID().toString());
        report.setProjectId(session.getProjectId());
        report.setSessionId(sessionId);
        report.setUserId(userId);
        report.setSourcesJson(json(validate(session.getProjectId(), content, readParagraphs)));
        report.setTitle(content.getTitle());
        report.setContentJson(json(content));
        investigationMapper.insertReport(report);
        return investigationMapper.report(report.getId());
    }

    @Override
    @Transactional
    public InvestigationReport update(
            String id,
            int expectedRevision,
            InvestigationReportContent content,
            String runId,
            Map<Long, String> readParagraphs,
            Long userId) {
        InvestigationReport report = lockEditable(id, expectedRevision, runId, userId);
        report.setSourcesJson(json(validate(report.getProjectId(), content, readParagraphs)));
        report.setTitle(content.getTitle());
        report.setContentJson(json(content));
        investigationMapper.updateDraft(report);
        return investigationMapper.report(id);
    }

    @Override
    @Transactional
    public InvestigationReport saveVersion(
            String id, int expectedRevision, String runId, Long userId) {
        InvestigationReport report = lockEditable(id, expectedRevision, runId, userId);
        // 工具重复保存同一草稿时直接复用版本。
        if (report.getSavedRevision() != report.getRevision()) {
            investigationMapper.insertVersion(id);
            investigationMapper.advanceVersion(id);
        }
        return investigationMapper.report(id);
    }
}
