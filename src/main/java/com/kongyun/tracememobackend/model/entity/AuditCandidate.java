package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

/** 可独立审核的候选，保留提取时的来源快照。 */
@Data
public class AuditCandidate {
    private Long id;

    private Long projectId;

    private Long documentId;

    private int candidateNumber;

    private String subject;

    private String attribute;

    private com.kongyun.tracememobackend.ai.model.FactType factType;

    private String value;

    private com.kongyun.tracememobackend.ai.model.StatementNature nature;

    private String evidenceJson;

    private com.kongyun.tracememobackend.model.enums.CandidateStatusEnum status;

    /** 由当前生效版本计算，不回写历史审核结果。 */
    private com.kongyun.tracememobackend.model.enums.CandidateEffectEnum effectiveState;

    private String reviewReason;

    private Long reviewerId;

    private java.time.LocalDateTime reviewedAt;
}
