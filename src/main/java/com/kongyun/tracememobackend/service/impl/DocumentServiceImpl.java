package com.kongyun.tracememobackend.service.impl;

import com.kongyun.tracememobackend.common.Page;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.manager.CosManager;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.vo.DocumentImportVO;
import com.kongyun.tracememobackend.service.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/** 负责项目资料的权限校验、COS存储、解析及事务一致性。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentServiceImpl implements DocumentService {
    private final CosManager cosManager;

    private final DocumentMapper documentMapper;

    private final ProjectMapper projectMapper;

    private final ProjectMemberService projectMemberService;

    private final DocumentParser documentParser;

    /** 写入资料前锁定项目，与项目归档、成员权限变更保持一致。 */
    private void requireWritable(Long projectId, Long userId) {
        ThrowUtils.throwIf(projectId == null || projectId <= 0, ErrorCode.PARAMS_ERROR);
        Project project = projectMapper.lockById(projectId);
        projectMemberService.requireManager(projectId, userId);
        ThrowUtils.throwIf(project == null, ErrorCode.NOT_FOUND_ERROR);
        ThrowUtils.throwIf(
                project.getStatus() != ProjectStatusEnum.ACTIVE,
                ErrorCode.OPERATION_ERROR,
                "归档项目不可修改");
    }

    /** 导入原始资料，保存COS对象标识并生成原文段落。 */
    @Override
    @Transactional
    public Long importDocument(
            Long projectId, String title, String fileType, byte[] content, Long userId) {
        return importSource(projectId, title, fileType, content, null, null, userId)
                .getDocumentId();
    }

    @Override
    @Transactional
    public DocumentImportVO importSource(
            Long projectId,
            String title,
            String fileType,
            byte[] content,
            Long previousDocumentId,
            String revisionReason,
            Long userId) {
        requireWritable(projectId, userId);
        ThrowUtils.throwIf(
                title == null || title.isBlank() || title.length() > 200,
                ErrorCode.PARAMS_ERROR,
                "资料名称应为1至200字符");
        ThrowUtils.throwIf(
                content == null || content.length == 0 || content.length > 5 * 1024 * 1024,
                ErrorCode.PARAMS_ERROR,
                "资料大小应在5MB以内");
        ThrowUtils.throwIf(
                !"txt".equals(fileType) && !"docx".equals(fileType),
                ErrorCode.PARAMS_ERROR,
                "仅支持TXT和DOCX");
        SourceDocument previous = null;
        Long groupId = null;
        int revisionNumber = 1;
        if (previousDocumentId != null) {
            previous = documentMapper.lockById(previousDocumentId);
            ThrowUtils.throwIf(
                    previous == null || !projectId.equals(previous.getProjectId()),
                    ErrorCode.PARAMS_ERROR,
                    "修订来源不属于当前项目或已删除");
            ThrowUtils.throwIf(
                    revisionReason == null
                            || revisionReason.isBlank()
                            || revisionReason.length() > 1000,
                    ErrorCode.PARAMS_ERROR,
                    "请填写1至1000字修订说明");
            groupId =
                    previous.getDocumentGroupId() == null
                            ? previous.getId()
                            : previous.getDocumentGroupId();
            var history = documentMapper.revisions(projectId, groupId);
            ThrowUtils.throwIf(
                    !history.getFirst().getId().equals(previousDocumentId),
                    ErrorCode.OPERATION_ERROR,
                    "该资料已有更新修订，请从最新版本继续修订");
            revisionNumber = history.getFirst().getRevisionNumber() + 1;
        }
        // 持有项目锁期间补齐历史文件哈希，兼容COS迁移前后已上传的资料。
        for (SourceDocument legacy : documentMapper.withoutHash(projectId)) {
            byte[] original = legacy.getContent();
            if (original == null && legacy.getObjectKey() != null) {
                try {
                    original = cosManager.getObject(legacy.getObjectKey());
                } catch (Exception exception) {
                    log.warn("历史资料哈希暂未补齐，资料ID：{}", legacy.getId(), exception);
                    continue;
                }
            }
            if (original != null) {
                legacy.setContentHash(hash(legacy.getFileType(), original));
                documentMapper.updateHash(legacy);
            }
        }
        String contentHash = hash(fileType, content);
        SourceDocument duplicate = documentMapper.findByHash(projectId, contentHash);
        if (duplicate != null) return importResult(duplicate, true);

        SourceDocument document = new SourceDocument();
        document.setProjectId(projectId);
        document.setTitle(title.strip());
        document.setFileType(fileType);
        document.setContentHash(contentHash);
        document.setDocumentGroupId(groupId);
        document.setPreviousDocumentId(previousDocumentId);
        document.setRevisionNumber(revisionNumber);
        document.setRevisionReason(previous == null ? "首次导入" : revisionReason.strip());
        String objectKey = "documents/" + projectId + "/" + UUID.randomUUID() + "." + fileType;
        // 先注册回滚清理，上传超时但远端已成功时也可清理本次唯一对象。
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status != STATUS_COMMITTED) {
                            try {
                                cosManager.deleteObject(objectKey);
                            } catch (RuntimeException exception) {
                                log.error("回滚清理COS资料失败，对象：{}", objectKey, exception);
                            }
                        }
                    }
                });
        cosManager.putObject(objectKey, content);
        document.setObjectKey(objectKey);
        document.setContent(content);
        document.setUploaderId(userId);
        document.setStatus(DocumentStatusEnum.FAILED);
        documentMapper.insert(document);
        if (groupId == null) {
            documentMapper.initializeGroup(document.getId());
            document.setDocumentGroupId(document.getId());
        }
        parse(document);
        return importResult(document, false);
    }

    private String hash(String fileType, byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(fileType.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            return HexFormat.of().formatHex(digest.digest(content));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private DocumentImportVO importResult(SourceDocument document, boolean duplicate) {
        DocumentImportVO result = new DocumentImportVO();
        result.setDocumentId(document.getId());
        result.setDuplicate(duplicate);
        result.setTitle(document.getTitle());
        result.setRevisionNumber(document.getRevisionNumber());
        return result;
    }

    @Override
    public List<SourceDocument> revisions(Long documentId, Long userId) {
        SourceDocument document = get(documentId, userId);
        Long groupId =
                document.getDocumentGroupId() == null
                        ? document.getId()
                        : document.getDocumentGroupId();
        return documentMapper.revisions(document.getProjectId(), groupId);
    }

    /** 解析失败也保留原始资料，供查看原因及重新解析。 */
    private void parse(SourceDocument document) {
        List<String> paragraphs;
        try {
            byte[] content = document.getContent();
            if (content == null && document.getObjectKey() != null) {
                content = cosManager.getObject(document.getObjectKey());
            }
            paragraphs = documentParser.parse(content, document.getFileType());
        } catch (Exception exception) {
            document.setStatus(DocumentStatusEnum.FAILED);
            document.setFailureReason("解析失败，请检查文件格式；TXT请使用UTF-8编码");
            documentMapper.updateResult(document);
            return;
        }
        documentMapper.deleteParagraphs(document.getId());
        int number = 0;
        for (String content : paragraphs) {
            SourceParagraph paragraph = new SourceParagraph();
            paragraph.setDocumentId(document.getId());
            paragraph.setParagraphNumber(++number);
            paragraph.setContent(content);
            documentMapper.insertParagraph(paragraph);
        }
        document.setStatus(DocumentStatusEnum.READY);
        document.setFailureReason(null);
        documentMapper.updateResult(document);
    }

    /** 校验项目成员权限后按名称分页查询资料。 */
    @Override
    public Page<SourceDocument> list(
            Long projectId, String keyword, int pageNum, int pageSize, Long userId) {
        projectMemberService.requireMember(projectId, userId);
        ThrowUtils.throwIf(pageNum < 1 || pageSize < 1 || pageSize > 100, ErrorCode.PARAMS_ERROR);
        String search = keyword == null ? "" : keyword.strip();
        Page<SourceDocument> page =
                new Page<>(pageNum, pageSize, documentMapper.count(projectId, search));
        page.setRecords(
                documentMapper.list(projectId, search, pageSize, (long) (pageNum - 1) * pageSize));
        return page;
    }

    /** 读取资料基本信息并校验访问权限。 */
    @Override
    public SourceDocument get(Long id, Long userId) {
        SourceDocument document = documentMapper.findById(id);
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR);
        projectMemberService.requireMember(document.getProjectId(), userId);
        return document;
    }

    /** 返回资料的原文段落，按段落顺序排列。 */
    @Override
    public List<SourceParagraph> paragraphs(Long id, Long userId) {
        get(id, userId);
        return documentMapper.paragraphs(id);
    }

    /** 重新读取原始资料并解析，失败时保留资料记录。 */
    @Override
    @Transactional
    public void retry(Long id, Long userId) {
        SourceDocument summary = get(id, userId);
        requireWritable(summary.getProjectId(), userId);
        SourceDocument document = documentMapper.lockById(id);
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR);
        parse(document);
    }

    /** 删除资料和段落，在同一事务中登记COS清理任务。 */
    @Override
    @Transactional
    public void delete(Long id, Long userId) {
        SourceDocument document = get(id, userId);
        requireWritable(document.getProjectId(), userId);
        // 删除任务与资料删除在同一事务提交，后台失败后继续重试。
        SourceDocument storedDocument = documentMapper.lockById(id);
        ThrowUtils.throwIf(storedDocument == null, ErrorCode.NOT_FOUND_ERROR);
        if (storedDocument.getObjectKey() != null) {
            documentMapper.enqueueCleanup(storedDocument.getObjectKey());
        }
        documentMapper.delete(id);
    }
}
