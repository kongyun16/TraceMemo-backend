package com.kongyun.tracememobackend;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kongyun.tracememobackend.ai.tools.ProjectInvestigationTools;
import com.kongyun.tracememobackend.exception.BusinessException;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.investigation.InvestigationReportContent;
import com.kongyun.tracememobackend.model.req.project.ProjectCreateRequest;
import com.kongyun.tracememobackend.service.*;

import dev.langchain4j.agent.tool.ToolSpecifications;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@SpringBootTest
@Transactional
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProjectInvestigationIntegrationTest {
    @Autowired ProjectChatService projectChatService;
    @Autowired ProjectService projectService;
    @Autowired UserService userService;
    @Autowired ProjectMemberService projectMemberService;
    @Autowired InvestigationReportService investigationReportService;
    @Autowired InvestigationMapper investigationMapper;
    @Autowired DocumentMapper documentMapper;
    @Autowired FactAuditMapper factAuditMapper;
    @Autowired ProjectChatMapper projectChatMapper;
    @Autowired ProjectMapper projectMapper;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired ObjectMapper objectMapper;
    Long userId;
    Long outsiderId;
    Long projectId;
    ProjectChatSession session;
    SourceDocument document;
    SourceParagraph paragraph;
    String runId;

    @BeforeAll
    void schema() throws Exception {
        try (var connection = jdbcTemplate.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource("sql/chat.sql"));
            try (var columns =
                    connection
                            .getMetaData()
                            .getColumns(
                                    connection.getCatalog(),
                                    null,
                                    "project_chat_session",
                                    "mode")) {
                if (!columns.next())
                    ScriptUtils.executeSqlScript(
                            connection,
                            new FileSystemResource("sql/investigation_chat_migration.sql"));
            }
            ScriptUtils.executeSqlScript(
                    connection, new FileSystemResource("sql/investigation.sql"));
        }
    }

    @BeforeEach
    void fixture() {
        String suffix = UUID.randomUUID().toString();
        userId = userService.userRegister("invest-" + suffix, "password123", "password123");
        outsiderId = userService.userRegister("invest-out-" + suffix, "password123", "password123");
        ProjectCreateRequest create = new ProjectCreateRequest();
        create.setProjectName("部署调查测试");
        projectId = projectService.create(create, userId);
        session = projectChatService.createInvestigation(projectId, "部署安排调查", userId);
        runId = UUID.randomUUID().toString();
        projectChatMapper.claim(session.getId(), runId);
        document = new SourceDocument();
        document.setProjectId(projectId);
        document.setTitle("迭代会议");
        document.setFileType("txt");
        document.setUploaderId(userId);
        document.setStatus(DocumentStatusEnum.READY);
        document.setRevisionNumber(1);
        documentMapper.insert(document);
        paragraph = new SourceParagraph();
        paragraph.setDocumentId(document.getId());
        paragraph.setParagraphNumber(1);
        paragraph.setContent("部署功能原计划18日交付，接口依赖尚未完成，建议改为21日，尚未确认。");
        documentMapper.insertParagraph(paragraph);
    }

    private ProjectInvestigationTools tools() {
        return new ProjectInvestigationTools(
                projectId,
                userId,
                session.getId(),
                runId,
                factAuditMapper,
                projectChatMapper,
                projectMemberService,
                text -> {},
                investigationMapper,
                documentMapper,
                investigationReportService);
    }

    private InvestigationReportContent content(Long paragraphId) {
        var content = new InvestigationReportContent();
        content.setTitle("部署交付调查");
        content.setSummary("调查迭代会议中的交付安排，资料中的建议尚未确认。");
        var finding = new InvestigationReportContent.Finding();
        finding.setText("纪要提出21日交付建议，尚未确认。");
        finding.setParagraphIds(List.of(paragraphId));
        content.setConclusions(List.of(finding));
        content.setConflicts(List.of());
        content.setGaps(List.of("缺少最终确认日期"));
        content.setSuggestions(List.of("向负责人确认时间"));
        return content;
    }

    @Test
    void investigatesSourcesAndPreservesReportVersions() throws Exception {
        var tools = tools();
        var specs = ToolSpecifications.toolSpecificationsFrom(tools);
        assertTrue(specs.stream().anyMatch(item -> item.name().equals("searchProjectFacts")));
        assertTrue(specs.stream().anyMatch(item -> item.name().equals("createReportDraft")));
        assertTrue(specs.stream().anyMatch(item -> item.name().equals("readDocumentParagraphs")));
        String search = objectMapper.writeValueAsString(tools.searchDocuments("接口", 1));
        assertTrue(search.contains(document.getTitle()));
        assertTrue(
                objectMapper
                        .writeValueAsString(tools.searchParagraphs("接口", 1))
                        .contains("paragraphNumber"));
        assertTrue(projectChatService.sessions(projectId, userId).isEmpty());
        assertEquals(
                session.getId(),
                projectChatService.investigations(projectId, userId).getFirst().getId());
        // 仅搜索目录不能充当已读取的原文引用。
        assertThrows(
                BusinessException.class, () -> tools.createReportDraft(content(paragraph.getId())));
        tools.readDocumentParagraphs(document.getId(), 1);
        tools.createReportDraft(content(paragraph.getId()));
        var report =
                investigationReportService.list(projectId, session.getId(), 1, userId).getFirst();
        assertEquals(1, report.getRevision());
        tools.saveReportVersion(report.getId(), 1);
        var first = investigationReportService.version(report.getId(), 1, userId);
        assertTrue(first.getSourcesJson().contains(paragraph.getContent()));
        tools.saveReportVersion(report.getId(), 1);
        assertEquals(1, investigationReportService.versions(report.getId(), 1, userId).size());
        var changed = content(paragraph.getId());
        changed.setSummary("补查后仍未找到确认依据");
        tools.updateReportDraft(report.getId(), 1, changed);
        assertEquals(
                first.getContentJson(),
                investigationReportService.version(report.getId(), 1, userId).getContentJson());
        assertThrows(
                BusinessException.class, () -> tools.updateReportDraft(report.getId(), 1, changed));
        tools.saveReportVersion(report.getId(), 2);
        assertEquals(2, investigationReportService.versions(report.getId(), 1, userId).size());
        assertTrue(factAuditMapper.facts(projectId).isEmpty());
        assertTrue(
                tools.traces().stream()
                        .anyMatch(trace -> trace.getName().equals("saveReportVersion")));
        // 删除原文不破坏历史报告快照。
        documentMapper.deleteParagraphs(document.getId());
        assertTrue(
                investigationReportService
                        .version(report.getId(), 1, userId)
                        .getSourcesJson()
                        .contains(paragraph.getContent()));
    }

    @Test
    void rejectsForeignProjectCitationsAndDetectsChangedEvidence() {
        ProjectCreateRequest create = new ProjectCreateRequest();
        create.setProjectName("其他项目");
        Long otherProject = projectService.create(create, userId);
        SourceDocument foreign = new SourceDocument();
        foreign.setProjectId(otherProject);
        foreign.setTitle("机密验收");
        foreign.setFileType("txt");
        foreign.setUploaderId(userId);
        foreign.setStatus(DocumentStatusEnum.READY);
        documentMapper.insert(foreign);
        SourceParagraph foreignParagraph = new SourceParagraph();
        foreignParagraph.setDocumentId(foreign.getId());
        foreignParagraph.setParagraphNumber(1);
        foreignParagraph.setContent("独立项目的机密计划");
        documentMapper.insertParagraph(foreignParagraph);
        var tools = tools();
        assertThrows(
                BusinessException.class, () -> tools.readDocumentParagraphs(foreign.getId(), 1));
        assertTrue(investigationMapper.searchDocuments(projectId, "机密", 0).isEmpty());
        assertTrue(investigationMapper.searchParagraphs(projectId, "机密", 0).isEmpty());
        assertThrows(
                BusinessException.class,
                () ->
                        investigationReportService.create(
                                session.getId(),
                                runId,
                                content(foreignParagraph.getId()),
                                Map.of(),
                                userId));
        tools.readDocumentParagraphs(document.getId(), 1);
        jdbcTemplate.update(
                "UPDATE source_paragraph SET content=? WHERE id=?", "更新后的原文", paragraph.getId());
        assertThrows(
                BusinessException.class, () -> tools.createReportDraft(content(paragraph.getId())));
    }

    @Test
    void enforcesProjectOwnershipReadEvidenceAndStop() {
        var tools = tools();
        assertThrows(BusinessException.class, () -> tools.readDocumentParagraphs(-1L, 1));
        tools.readDocumentParagraphs(document.getId(), 1);
        assertThrows(BusinessException.class, () -> tools.createReportDraft(content(-1L)));
        tools.createReportDraft(content(paragraph.getId()));
        var report = investigationReportService.list(projectId, null, 1, userId).getFirst();
        assertThrows(
                BusinessException.class,
                () -> investigationReportService.get(report.getId(), outsiderId));
        assertThrows(
                BusinessException.class,
                () -> investigationReportService.list(projectId, null, 1, outsiderId));
        assertThrows(
                BusinessException.class,
                () ->
                        investigationReportService.update(
                                report.getId(), 1, content(paragraph.getId()), null, null, userId));
        projectChatMapper.release(session.getId(), runId);
        assertThrows(BusinessException.class, () -> tools.saveReportVersion(report.getId(), 1));
        var edited =
                investigationReportService.update(
                        report.getId(), 1, content(paragraph.getId()), null, null, userId);
        assertEquals(2, edited.getRevision());
        projectMapper.updateStatus(projectId, ProjectStatusEnum.ARCHIVED);
        assertThrows(
                BusinessException.class,
                () -> investigationReportService.saveVersion(report.getId(), 2, null, userId));
        assertNotNull(investigationReportService.get(report.getId(), userId));
    }
}
