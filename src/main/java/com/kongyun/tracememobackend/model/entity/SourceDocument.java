package com.kongyun.tracememobackend.model.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kongyun.tracememobackend.model.enums.DocumentStatusEnum;

import lombok.Data;

import java.time.LocalDateTime;

/** 资料元数据，关联COS原文件及解析结果。 */
@Data
public class SourceDocument {

    /** 资料ID。 */
    private Long id;

    /** 所属项目ID。 */
    private Long projectId;

    /** 资料名称。 */
    private String title;

    /** 原文件格式。 */
    private String fileType;

    @JsonIgnore
    /** 历史原文件或本次解析的临时字节，新资料不将此字段入库。 */
    private byte[] content;

    @JsonIgnore
    /** COS对象标识，仅供服务端读写。 */
    private String objectKey;

    /** 文件格式与原始字节的SHA-256，用于同项目精确去重。 */
    private String contentHash;

    /** 首次导入资料ID，修订版共用该分组标识。 */
    private Long documentGroupId;

    /** 本次修订基于的资料ID。 */
    private Long previousDocumentId;

    /** 资料修订序号，每份修订独立保存原文件与段落。 */
    private int revisionNumber = 1;

    /** 上传修订版时填写的变化说明。 */
    private String revisionReason;

    /** 上传成员ID。 */
    private Long uploaderId;

    /** 资料解析状态。 */
    private DocumentStatusEnum status;

    /** 解析失败时展示的提示。 */
    private String failureReason;

    /** 资料创建时间。 */
    private LocalDateTime createTime;
}
