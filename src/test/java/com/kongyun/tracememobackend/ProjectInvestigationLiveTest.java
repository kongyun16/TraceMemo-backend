package com.kongyun.tracememobackend;

import static org.junit.jupiter.api.Assertions.*;

import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.project.*;
import com.kongyun.tracememobackend.service.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

/** 显式启用才调用真实模型，平时测试不会消耗模型额度。 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "RUN_INVESTIGATION_LIVE", matches = "true")
class ProjectInvestigationLiveTest {
    @Autowired ProjectChatService projectChatService;
    @Autowired ProjectService projectService;
    @Autowired UserService userService;
    @Autowired DocumentMapper documentMapper;
    @Autowired InvestigationReportService investigationReportService;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void modelInvestigatesAndWritesCitedReportThroughStreamingChat() throws Exception {
        Long userId =
                userService.userRegister(
                        "live-invest-" + UUID.randomUUID(), "password123", "password123");
        Long projectId = null;
        String sessionId = null;
        try {
            ProjectCreateRequest create = new ProjectCreateRequest();
            create.setProjectName("调查Agent真实模型测试");
            projectId = projectService.create(create, userId);
            SourceDocument document = new SourceDocument();
            document.setProjectId(projectId);
            document.setTitle("部署纪要");
            document.setFileType("txt");
            document.setUploaderId(userId);
            document.setStatus(DocumentStatusEnum.READY);
            document.setRevisionNumber(1);
            documentMapper.insert(document);
            String[] texts = {
                "12月10日经理确认部署功能18日内部验收，林晨负责后端。",
                "12月14日接口权限联调未完成，会议建议改到21日，尚未确认。",
                "12月15日测试仍按18日准备，尚无生产上线日期和人工恢复负责人记录。"
            };
            for (int index = 0; index < texts.length; index++) {
                SourceParagraph paragraph = new SourceParagraph();
                paragraph.setDocumentId(document.getId());
                paragraph.setParagraphNumber(index + 1);
                paragraph.setContent(texts[index]);
                documentMapper.insertParagraph(paragraph);
            }
            var session = projectChatService.createInvestigation(projectId, "部署安排调查", userId);
            sessionId = session.getId();
            ProjectChatRequest request = new ProjectChatRequest();
            request.setSessionId(sessionId);
            request.setMessage("调查部署交付安排。请检索并读完部署纪要的3段原文，区分已确认日期与改期建议，列出信息缺口，创建报告草稿并保存版本，再简短总结。");
            projectChatService.send(request, userId);
            ProjectChatMessage answer = null;
            for (int attempt = 0; attempt < 500; attempt++) {
                var rows = projectChatService.messages(sessionId, null, userId);
                if (!rows.isEmpty()
                        && rows.getLast().getStatus() != ChatMessageStatusEnum.RUNNING) {
                    answer = rows.getLast();
                    break;
                }
                Thread.sleep(500);
            }
            assertNotNull(answer, "调查应在超时前结束");
            assertEquals(ChatMessageStatusEnum.COMPLETED, answer.getStatus(), answer.getContent());
            assertTrue(answer.getToolEventsJson().contains("readDocumentParagraphs"));
            var reports = investigationReportService.list(projectId, sessionId, 1, userId);
            assertFalse(reports.isEmpty(), "真实模型应创建报告");
            var report = investigationReportService.get(reports.getFirst().getId(), userId);
            assertTrue(report.getCurrentVersion() > 0, "真实模型应保存版本");
            assertTrue(report.getSourcesJson().contains("paragraphId"));
            assertTrue(report.getContentJson().contains("gaps"));
        } finally {
            if (sessionId != null) projectChatService.stop(sessionId, userId);
            if (projectId != null) {
                jdbcTemplate.update(
                        "DELETE v FROM investigation_report_version v JOIN investigation_report r"
                            + " ON v.reportId=r.id WHERE r.projectId=?",
                        projectId);
                jdbcTemplate.update(
                        "DELETE FROM investigation_report WHERE projectId=?", projectId);
                jdbcTemplate.update(
                        "DELETE FROM project_chat_message WHERE sessionId IN (SELECT id FROM"
                            + " project_chat_session WHERE projectId=?)",
                        projectId);
                jdbcTemplate.update(
                        "DELETE FROM project_chat_session WHERE projectId=?", projectId);
                jdbcTemplate.update(
                        "DELETE p FROM source_paragraph p JOIN source_document d ON"
                            + " d.id=p.documentId WHERE d.projectId=?",
                        projectId);
                jdbcTemplate.update("DELETE FROM source_document WHERE projectId=?", projectId);
                jdbcTemplate.update("DELETE FROM project_member WHERE projectId=?", projectId);
                jdbcTemplate.update("DELETE FROM project WHERE id=?", projectId);
            }
            jdbcTemplate.update("DELETE FROM user WHERE id=?", userId);
        }
    }
}
