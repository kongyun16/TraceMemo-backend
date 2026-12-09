package com.kongyun.tracememobackend.ai;

import dev.langchain4j.service.SystemMessage;
import com.kongyun.tracememobackend.ai.model.ReviewResult;

public interface AiDocumentReviewService {
    /**
     * 从单份资料中提取待人工审核的候选事实
     * @param message 带documentId、title、paragraphs的JSON，段落包含paragraphId和text
     * @return 候选事实及人工关注事项
     */
    @SystemMessage(fromResource = "prompt/document-review.txt")
    ReviewResult reviewDocument(String message);
}
