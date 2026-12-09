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
        String s = aiDocumentReviewService.reviewDocument("我是违法的");
        Assertions.assertNotNull(s);
    }
}