package com.kongyun.tracememobackend;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kongyun.tracememobackend.ai.model.*;
import com.kongyun.tracememobackend.exception.BusinessException;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.project.*;
import com.kongyun.tracememobackend.service.*;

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
class FactAuditIntegrationTest {
    @Autowired FactAuditService factAuditService;
    @Autowired ProjectService projectService;
    @Autowired UserService userService;
    @Autowired DocumentMapper documentMapper;
    @Autowired DocumentExtractionMapper documentExtractionMapper;
    @Autowired FactAuditMapper factAuditMapper;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeAll
    void schema() throws Exception {
        try (var connection = jdbcTemplate.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource("sql/audit.sql"));
        }
    }

    private Long document(Long projectId, Long userId, String value) throws Exception {
        SourceDocument document = new SourceDocument();
        document.setProjectId(projectId);
        document.setTitle("测试纪要");
        document.setFileType("txt");
        document.setUploaderId(userId);
        document.setStatus(DocumentStatusEnum.READY);
        documentMapper.insert(document);
        SourceParagraph paragraph = new SourceParagraph();
        paragraph.setDocumentId(document.getId());
        paragraph.setParagraphNumber(1);
        paragraph.setContent("样片计划于" + value + "交付。");
        documentMapper.insertParagraph(paragraph);
        Long paragraphId = documentMapper.paragraphs(document.getId()).getFirst().getId();
        SourceEvidence evidence = new SourceEvidence();
        evidence.setParagraphId(paragraphId);
        evidence.setQuote(paragraph.getContent());
        FactCandidate candidate = new FactCandidate();
        candidate.setSubject("样片");
        candidate.setAttribute("交付日期");
        candidate.setFactType(FactType.DELIVERY_DATE);
        candidate.setNature(StatementNature.PLAN);
        candidate.setValue(value);
        candidate.setEvidence(List.of(evidence));
        ReviewResult result = new ReviewResult();
        result.setCandidates(List.of(candidate));
        result.setWarnings(List.of());
        String attempt = UUID.randomUUID().toString();
        documentExtractionMapper.insert(document.getId(), userId, attempt);
        DocumentExtraction extraction = new DocumentExtraction();
        extraction.setDocumentId(document.getId());
        extraction.setAttemptId(attempt);
        extraction.setStatus(ExtractionStatusEnum.READY);
        extraction.setResultJson(objectMapper.writeValueAsString(result));
        documentExtractionMapper.complete(extraction);
        return document.getId();
    }

    private FactReviewRequest approve(Long candidateId, int version) {
        FactReviewRequest request = new FactReviewRequest();
        request.setCandidateId(candidateId);
        request.setExpectedVersion(version);
        request.setAction(ReviewActionEnum.APPROVE);
        request.setReason("已核对原文");
        return request;
    }

    @Test
    void confirmsCorrectsRejectsRevokesAndPreservesHistory() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Long userId = userService.userRegister("audit-" + suffix, "password123", "password123");
        Long outsider =
                userService.userRegister("outsider-" + suffix, "password123", "password123");
        ProjectCreateRequest create = new ProjectCreateRequest();
        create.setProjectName("审核测试");
        Long projectId = projectService.create(create, userId);
        Long documentId = document(projectId, userId, "12月11日");
        var first = factAuditService.candidates(documentId, userId).getFirst();
        assertEquals(
                first.getId(), factAuditService.candidates(documentId, userId).getFirst().getId());
        assertThrows(
                BusinessException.class, () -> factAuditService.candidates(documentId, outsider));
        factAuditService.review(approve(first.getId(), 0), userId);
        FactItem fact = factAuditService.facts(projectId, userId).getFirst();
        assertEquals("12月11日", fact.getValue());
        assertEquals(
                CandidateEffectEnum.ACTIVE,
                factAuditService.candidates(documentId, userId).getFirst().getEffectiveState());
        assertThrows(
                BusinessException.class,
                () -> factAuditService.review(approve(first.getId(), 1), userId));

        Long changedId = document(projectId, userId, "12月15日");
        var changed = factAuditService.candidates(changedId, userId).getFirst();
        assertThrows(
                BusinessException.class,
                () -> factAuditService.review(approve(changed.getId(), 0), userId));
        var corrected = approve(changed.getId(), 1);
        corrected.setCorrectedValue("12月14日");
        corrected.setReason("原文日期另经确认修正");
        factAuditService.review(corrected, userId);
        fact = factAuditService.facts(projectId, userId).getFirst();
        assertEquals(2, fact.getVersion());
        assertEquals("12月14日", fact.getValue());
        assertEquals(
                CandidateEffectEnum.SUPERSEDED,
                factAuditService.candidates(documentId, userId).getFirst().getEffectiveState());

        Long rejectedId = document(projectId, userId, "12月18日");
        var rejected = factAuditService.candidates(rejectedId, userId).getFirst();
        var reject = approve(rejected.getId(), 2);
        reject.setAction(ReviewActionEnum.REJECT);
        reject.setReason("未获确认");
        factAuditService.review(reject, userId);
        assertEquals("12月14日", factAuditService.facts(projectId, userId).getFirst().getValue());
        assertEquals(
                CandidateStatusEnum.REJECTED,
                factAuditMapper.candidate(rejected.getId()).getStatus());

        var revoke = new FactReviewRequest();
        revoke.setFactId(fact.getId());
        revoke.setExpectedVersion(2);
        revoke.setAction(ReviewActionEnum.REVOKE);
        revoke.setReason("客户撤回承诺");
        factAuditService.review(revoke, userId);
        assertNull(factAuditService.facts(projectId, userId).getFirst().getCurrentVersionId());
        assertEquals(
                CandidateEffectEnum.REVOKED,
                factAuditService.candidates(changedId, userId).getFirst().getEffectiveState());
        assertEquals(2, factAuditService.versions(fact.getId(), userId).size());
        assertEquals(4, factAuditService.reviews(fact.getId(), userId).size());
        Long factId = fact.getId();
        assertThrows(BusinessException.class, () -> factAuditService.versions(factId, outsider));
        documentMapper.delete(documentId);
        assertTrue(
                factAuditService
                        .versions(factId, userId)
                        .getFirst()
                        .getSourceSnapshot()
                        .contains("样片计划"));
    }
}
