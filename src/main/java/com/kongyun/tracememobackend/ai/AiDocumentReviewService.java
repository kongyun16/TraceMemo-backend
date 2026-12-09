package com.kongyun.tracememobackend.ai;

import dev.langchain4j.service.SystemMessage;

public interface AiDocumentReviewService {
    /**
     * 审核对应的Document文件信息
     * @param message 输入文本
     * @return 审核结果
     */
    @SystemMessage(fromResource = "prompt/document-review.txt")
    String reviewDocument(String message);
}
