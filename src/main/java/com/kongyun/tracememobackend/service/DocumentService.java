package com.kongyun.tracememobackend.service;

import com.kongyun.tracememobackend.common.Page;
import com.kongyun.tracememobackend.model.entity.SourceDocument;
import com.kongyun.tracememobackend.model.entity.SourceParagraph;
import java.util.List;

public interface DocumentService {
    Long importDocument(Long projectId, String title, String fileType, byte[] content, Long userId);
    Page<SourceDocument> list(Long projectId, String keyword, int pageNum, int pageSize, Long userId);
    SourceDocument get(Long id, Long userId);
    List<SourceParagraph> paragraphs(Long id, Long userId);
    void retry(Long id, Long userId);
    void delete(Long id, Long userId);
}
