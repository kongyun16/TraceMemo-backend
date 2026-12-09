package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

/** 人工操作审计记录，包括版本变化与理由。 */
@Data
public class ReviewRecord {
    private Long id;

    private Long projectId;

    private Long factId;

    private Long candidateId;

    private com.kongyun.tracememobackend.model.enums.ReviewActionEnum action;

    private int beforeVersion;

    private int afterVersion;

    private Long operatorId;

    private String reason;

    private java.time.LocalDateTime createTime;
}
