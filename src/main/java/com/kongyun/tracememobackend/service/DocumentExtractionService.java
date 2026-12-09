package com.kongyun.tracememobackend.service;

import com.kongyun.tracememobackend.model.entity.DocumentExtraction;

public interface DocumentExtractionService {
    /** 提取或重试失败任务，已有成功结果直接返回。 */
    DocumentExtraction extract(Long documentId, Long userId);

    /** 按资料查询已保存的提取结果。 */
    DocumentExtraction get(Long documentId, Long userId);
}
