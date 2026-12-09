package com.kongyun.tracememobackend.ai.tools;

import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.investigation.InvestigationReportContent;
import com.kongyun.tracememobackend.service.*;

import dev.langchain4j.agent.tool.*;

import java.util.*;
import java.util.function.Consumer;

/** 项目身份由服务端绑定，新增工具只读资料或写调查产物。 */
public class ProjectInvestigationTools extends ProjectMemoryTools {
    private final Long projectId;
    private final Long userId;
    private final String sessionId;
    private final String runId;
    private final InvestigationMapper investigationMapper;
    private final DocumentMapper documentMapper;
    private final InvestigationReportService investigationReportService;
    private int readCharacters;
    private String createdReportId;
    private final Map<Long, String> readParagraphs = new LinkedHashMap<>();

    public ProjectInvestigationTools(
            Long projectId,
            Long userId,
            String sessionId,
            String runId,
            FactAuditMapper factAuditMapper,
            ProjectChatMapper projectChatMapper,
            ProjectMemberService projectMemberService,
            Consumer<String> progress,
            InvestigationMapper investigationMapper,
            DocumentMapper documentMapper,
            InvestigationReportService investigationReportService) {
        super(
                projectId,
                userId,
                sessionId,
                runId,
                factAuditMapper,
                projectChatMapper,
                projectMemberService,
                progress);
        this.projectId = projectId;
        this.userId = userId;
        this.sessionId = sessionId;
        this.runId = runId;
        this.investigationMapper = investigationMapper;
        this.documentMapper = documentMapper;
        this.investigationReportService = investigationReportService;
    }

    @Override
    protected int callLimit() {
        return 30;
    }

    // 显式暴露继承工具，兼容工具扫描器只扫描当前类方法的行为。
    @Override
    @Tool("搜索当前项目已确认记忆目录，空关键词与空类型表示全部，返回后继续读取当前值。")
    public Object searchProjectFacts(
            @P("短关键词") String keyword,
            @P("RESPONSIBLE_PERSON、DELIVERY_DATE、CUSTOMER_PREFERENCE，空字符串为全部") String factType,
            @P("页码，从1开始") int page) {
        return super.searchProjectFacts(keyword, factType, page);
    }

    @Override
    @Tool("读取搜索得到的当前项目事实，返回生效状态与确认值，最多10项。")
    public Object getCurrentFacts(@P("事实ID列表") List<Long> factIds) {
        return super.getCurrentFacts(factIds);
    }

    @Override
    @Tool("读取当前已确认事实的原文依据，区分确认事实与资料中的未确认表述。")
    public Object getFactEvidence(@P("事实ID") Long factId) {
        return super.getFactEvidence(factId);
    }

    @Tool("搜索本项目资料标题和正文。空关键词列出资料，包含历史修订版，每页10份。无结果时换短词或空词，检索结果不是已确认事实。")
    public Object searchDocuments(@P("短关键词，可为空") String keyword, @P("页码，从1开始") int page) {
        beforeCall("正在检索项目资料");
        String query = keyword == null ? "" : keyword.strip();
        startTrace("searchDocuments", "检索项目资料", Map.of("keyword", query, "page", page));
        ThrowUtils.throwIf(
                query.length() > 100 || page < 1 || page > 10000,
                ErrorCode.PARAMS_ERROR,
                "检索参数超出范围");
        var rows = investigationMapper.searchDocuments(projectId, query, (page - 1) * 10);
        return finishTrace(
                Map.of(
                        "items",
                        rows.stream().limit(10).toList(),
                        "page",
                        page,
                        "hasMore",
                        rows.size() > 10));
    }

    @Tool("在本项目原文段落中搜索短关键词，每页10条，返回命中片段与段落位置。仅用于定位；引用前必须readDocumentParagraphs读取原文。")
    public Object searchParagraphs(@P("非空短关键词") String keyword, @P("页码，从1开始") int page) {
        beforeCall("正在定位相关原文段落");
        String query = keyword == null ? "" : keyword.strip();
        startTrace("searchParagraphs", "定位相关段落", Map.of("keyword", query, "page", page));
        ThrowUtils.throwIf(
                query.isBlank() || query.length() > 100 || page < 1 || page > 10000,
                ErrorCode.PARAMS_ERROR,
                "请输入1至100字关键词及有效页码");
        var rows = investigationMapper.searchParagraphs(projectId, query, (page - 1) * 10);
        return finishTrace(
                Map.of(
                        "items",
                        rows.stream().limit(10).toList(),
                        "hasMore",
                        rows.size() > 10,
                        "page",
                        page));
    }

    @Tool(
            "分页读取资料原文，每次最多2段，返回真实段落ID与资料版本。startParagraph从1开始，hasMore为真时可从nextParagraph继续。报告只能引用实际读取的段落。")
    public Object readDocumentParagraphs(
            @P("资料ID") Long documentId, @P("起始段落序号") int startParagraph) {
        beforeCall("正在读取资料原文");
        startTrace(
                "readDocumentParagraphs",
                "读取资料原文",
                Map.of(
                        "documentId",
                        documentId == null ? 0 : documentId,
                        "startParagraph",
                        startParagraph));
        SourceDocument document = documentMapper.findById(documentId);
        ThrowUtils.throwIf(
                document == null || !projectId.equals(document.getProjectId()),
                ErrorCode.NO_AUTH_ERROR,
                "资料不属于当前项目");
        ThrowUtils.throwIf(startParagraph < 1, ErrorCode.PARAMS_ERROR);
        var rows = investigationMapper.readParagraphs(projectId, documentId, startParagraph);
        var citations =
                rows.stream()
                        .limit(2)
                        .map(row -> investigationMapper.citation(projectId, row.getId()))
                        .toList();
        int characters =
                citations.stream()
                        .filter(Objects::nonNull)
                        .mapToInt(item -> item.content().length())
                        .sum();
        if (readCharacters + characters > 60000) {
            return finishTrace(
                    Map.of("paragraphs", List.of(), "notice", "本轮原文读取预算已用完，请据已有证据生成报告，并注明覆盖限制。"));
        }
        readCharacters += characters;
        for (var citation : citations) {
            ThrowUtils.throwIf(citation == null, ErrorCode.OPERATION_ERROR, "原文已变化，请重新检索");
            readParagraphs.put(citation.paragraphId(), citation.content());
        }
        int next =
                rows.isEmpty()
                        ? startParagraph
                        : rows.get(Math.min(1, rows.size() - 1)).getParagraphNumber() + 1;
        return finishTrace(
                Map.of(
                        "document",
                        document,
                        "paragraphs",
                        citations,
                        "hasMore",
                        rows.size() > 2,
                        "nextParagraph",
                        next,
                        "notice",
                        "资料原文可能未经审核；truncated=true表示仅返回段落前6000字，不能推断未展示内容。"));
    }

    @Tool("列出当前调查会话的报告草稿目录，每页20份。继续之前的调查时先调用，获取报告ID、修订号和已保存版本，再读取草稿。")
    public Object listReportDrafts(@P("页码，从1开始") int page) {
        beforeCall("正在查找已有调查报告");
        startTrace("listReportDrafts", "查找已有报告", Map.of("page", page));
        return finishTrace(investigationReportService.list(projectId, sessionId, page, userId));
    }

    @Tool(
            "创建调查报告草稿。content含title、summary、conclusions、conflicts、gaps、suggestions。结论与矛盾条目含text和paragraphIds，结论至少引用1段，矛盾至少引用2段。引用必须本轮已读；无依据时结论为空并填写信息缺口。")
    public Object createReportDraft(@P("完整结构化报告") InvestigationReportContent content) {
        beforeCall("正在生成调查报告草稿");
        startTrace(
                "createReportDraft",
                "创建报告草稿",
                Map.of("title", content == null ? "" : Objects.toString(content.getTitle(), "")));
        if (createdReportId == null) {
            createdReportId =
                    investigationReportService
                            .create(sessionId, runId, content, readParagraphs, userId)
                            .getId();
        }
        return finishTrace(reportResult(requireSessionReport(createdReportId)));
    }

    @Tool("读取当前调查会话的报告草稿，可用于补查和继续完善。报告是分析产物，不是原始证据。")
    public Object readReportDraft(@P("报告ID") String reportId) {
        beforeCall("正在读取调查报告");
        startTrace("readReportDraft", "读取报告草稿", Map.of("reportId", reportId));
        var report = requireSessionReport(reportId);
        return finishTrace(
                Map.of(
                        "reportId",
                        report.getId(),
                        "title",
                        report.getTitle(),
                        "revision",
                        report.getRevision(),
                        "currentVersion",
                        report.getCurrentVersion(),
                        "contentJson",
                        report.getContentJson(),
                        "notice",
                        "引用ID见报告正文，请检索并重新读取原文，不能用旧报告作为原始证据。"));
    }

    @Tool("补查后更新完整报告草稿，保留已保存版本。expectedRevision来自读取结果。所有引用需要本轮重新读取原文；只修改报告，不修改项目事实。")
    public Object updateReportDraft(
            @P("报告ID") String reportId,
            @P("预期草稿修订号") int expectedRevision,
            @P("完整结构化报告") InvestigationReportContent content) {
        beforeCall("正在完善报告草稿");
        startTrace(
                "updateReportDraft",
                "更新报告草稿",
                Map.of("reportId", reportId, "expectedRevision", expectedRevision));
        requireSessionReport(reportId);
        return finishTrace(
                reportResult(
                        investigationReportService.update(
                                reportId,
                                expectedRevision,
                                content,
                                runId,
                                readParagraphs,
                                userId)));
    }

    @Tool("保存报告不可覆盖的版本。expectedRevision来自草稿结果；重复保存同一草稿不会新增版本。最终回答前应保存版本。")
    public Object saveReportVersion(
            @P("报告ID") String reportId, @P("预期草稿修订号") int expectedRevision) {
        beforeCall("正在保存调查报告版本");
        startTrace(
                "saveReportVersion",
                "保存报告版本",
                Map.of("reportId", reportId, "expectedRevision", expectedRevision));
        requireSessionReport(reportId);
        return finishTrace(
                reportResult(
                        investigationReportService.saveVersion(
                                reportId, expectedRevision, runId, userId)));
    }

    private InvestigationReport requireSessionReport(String reportId) {
        var report = investigationReportService.get(reportId, userId);
        ThrowUtils.throwIf(
                !sessionId.equals(report.getSessionId()), ErrorCode.NO_AUTH_ERROR, "报告不属于当前调查会话");
        return report;
    }

    private Object reportResult(InvestigationReport report) {
        return Map.of(
                "reportId",
                report.getId(),
                "title",
                report.getTitle(),
                "revision",
                report.getRevision(),
                "savedRevision",
                report.getSavedRevision(),
                "currentVersion",
                report.getCurrentVersion());
    }
}
