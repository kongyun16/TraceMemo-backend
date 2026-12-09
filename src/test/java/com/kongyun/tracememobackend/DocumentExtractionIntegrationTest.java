package com.kongyun.tracememobackend;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.kongyun.tracememobackend.ai.AiDocumentReviewService;
import com.kongyun.tracememobackend.ai.model.*;
import com.kongyun.tracememobackend.exception.BusinessException;
import com.kongyun.tracememobackend.mapper.DocumentMapper;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.project.ProjectCreateRequest;
import com.kongyun.tracememobackend.service.*;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.*;

@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DocumentExtractionIntegrationTest {
    @Autowired DocumentExtractionService documentExtractionService;
    @Autowired ProjectService projectService;
    @Autowired UserService userService;
    @Autowired DocumentMapper documentMapper;
    @Autowired JdbcTemplate jdbcTemplate;
    @MockitoBean AiDocumentReviewService aiDocumentReviewService;

    @BeforeAll
    void schema() throws Exception {
        try (var connection = jdbcTemplate.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource("sql/extraction.sql"));
            try (var columns =
                    connection
                            .getMetaData()
                            .getColumns(
                                    connection.getCatalog(),
                                    null,
                                    "document_extraction",
                                    "attemptId")) {
                if (!columns.next()) {
                    try (var statement = connection.createStatement()) {
                        statement.execute(
                                "ALTER TABLE document_extraction ADD COLUMN attemptId VARCHAR(36)"
                                    + " NOT NULL DEFAULT ''");
                    }
                }
            }
        }
    }

    @Test
    void validatesEvidenceRetriesAndReusesSavedResult() {
        String suffix = UUID.randomUUID().toString();
        Long managerId =
                userService.userRegister("extract-" + suffix, "password123", "password123");
        Long outsiderId =
                userService.userRegister("outside-" + suffix, "password123", "password123");
        Long projectId = null;
        Long documentId = null;
        try {
            ProjectCreateRequest request = new ProjectCreateRequest();
            request.setProjectName("提取流程测试");
            projectId = projectService.create(request, managerId);
            SourceDocument document = new SourceDocument();
            document.setProjectId(projectId);
            document.setTitle("纪要");
            document.setFileType("txt");
            document.setUploaderId(managerId);
            document.setStatus(DocumentStatusEnum.READY);
            documentMapper.insert(document);
            documentId = document.getId();
            SourceParagraph paragraph = new SourceParagraph();
            paragraph.setDocumentId(documentId);
            paragraph.setParagraphNumber(1);
            paragraph.setContent("李昕负责后端开发。");
            documentMapper.insertParagraph(paragraph);
            Long targetId = documentId;
            assertThrows(
                    BusinessException.class,
                    () -> documentExtractionService.extract(targetId, outsiderId));
            SourceEvidence evidence = new SourceEvidence();
            evidence.setParagraphId(documentMapper.paragraphs(documentId).getFirst().getId());
            evidence.setQuote("不存在的引文");
            FactCandidate candidate = new FactCandidate();
            candidate.setFactType(FactType.RESPONSIBLE_PERSON);
            candidate.setSubject("后端开发");
            candidate.setAttribute("负责人");
            candidate.setValue("李昕");
            candidate.setNature(StatementNature.ASSERTION);
            candidate.setEvidence(List.of(evidence));
            ReviewResult result = new ReviewResult();
            result.setCandidates(List.of(candidate));
            result.setWarnings(List.of());
            when(aiDocumentReviewService.reviewDocument(anyString())).thenReturn(result);
            assertEquals(
                    ExtractionStatusEnum.FAILED,
                    documentExtractionService.extract(documentId, managerId).getStatus());
            evidence.setQuote("李昕负责后端开发。");
            assertEquals(
                    ExtractionStatusEnum.READY,
                    documentExtractionService.extract(documentId, managerId).getStatus());
            assertEquals(
                    1,
                    documentExtractionService
                            .get(documentId, managerId)
                            .getResult()
                            .getCandidates()
                            .size());
            documentExtractionService.extract(documentId, managerId);
            verify(aiDocumentReviewService, times(2)).reviewDocument(anyString());
        } finally {
            if (documentId != null) documentMapper.delete(documentId);
            if (projectId != null) {
                jdbcTemplate.update("DELETE FROM project_member WHERE projectId=?", projectId);
                jdbcTemplate.update("DELETE FROM project WHERE id=?", projectId);
            }
            jdbcTemplate.update("DELETE FROM user WHERE id IN (?,?)", managerId, outsiderId);
        }
    }
}
