package com.kongyun.tracememobackend.ai;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import org.springframework.boot.test.context.SpringBootTest;
@SpringBootTest
class AiDocumentReviewServiceTest {
    @Resource
    private AiDocumentReviewService aiDocumentReviewService;
    @Test
    void reviewDocument() {
        var result = aiDocumentReviewService.reviewDocument("{\"documentId\":1,\"title\":\"周会\",\"paragraphs\":[{\"paragraphId\":101,\"text\":\"李昕负责后端开发。\"}]}");
        Assertions.assertNotNull(result);
        Assertions.assertNotNull(result.getCandidates());
        Assertions.assertNotNull(result.getWarnings());
        Assertions.assertFalse(result.getCandidates().isEmpty());
        result.getCandidates().forEach(candidate -> {
            Assertions.assertNotNull(candidate.getNature());
            Assertions.assertFalse(candidate.getEvidence().isEmpty());
            candidate.getEvidence().forEach(evidence -> {
                Assertions.assertEquals(101L, evidence.getParagraphId());
                Assertions.assertFalse(evidence.getQuote().isBlank());
                Assertions.assertTrue("李昕负责后端开发。".contains(evidence.getQuote()));
            });
        });
    }
}