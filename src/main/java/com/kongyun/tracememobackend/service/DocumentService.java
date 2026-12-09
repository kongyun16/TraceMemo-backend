package com.kongyun.tracememobackend.service;

import com.kongyun.tracememobackend.common.Page;
import com.kongyun.tracememobackend.model.entity.SourceDocument;
import com.kongyun.tracememobackend.model.entity.SourceParagraph;

import java.util.List;

/** 项目资料导入、查询和维护服务。 */
public interface DocumentService {
    /** 导入原始资料，保存COS对象标识并生成原文段落。 */
    Long importDocument(Long projectId, String title, String fileType, byte[] content, Long userId);

    /** 导入或创建修订版，同内容复用现有资料。 */
    com.kongyun.tracememobackend.model.vo.DocumentImportVO importSource(
            Long projectId,
            String title,
            String fileType,
            byte[] content,
            Long previousDocumentId,
            String revisionReason,
            Long userId);

    /** 查询同一资料的修订历史。 */
    List<SourceDocument> revisions(Long documentId, Long userId);

    /** 校验项目成员权限后按名称分页查询资料。 */
    Page<SourceDocument> list(
            Long projectId, String keyword, int pageNum, int pageSize, Long userId);

    /** 读取资料基本信息并校验访问权限。 */
    SourceDocument get(Long id, Long userId);

    /** 返回资料的原文段落，按段落顺序排列。 */
    List<SourceParagraph> paragraphs(Long id, Long userId);

    /** 重新读取原始资料并解析，失败时保留资料记录。 */
    void retry(Long id, Long userId);

    /** 删除资料和段落，在同一事务中登记COS清理任务。 */
    void delete(Long id, Long userId);
}
