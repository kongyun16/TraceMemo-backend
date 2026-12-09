package com.kongyun.tracememobackend.ai.model;

import lombok.Data;

import java.util.List;

@Data
public class FactCandidate {

    /** 负责人、交付日期或客户偏好。 */
    private FactType factType;

    /** 原文明确提到的主体。 */
    private String subject;

    /** 单一属性，例如负责人或计划完成时间。 */
    private String attribute;

    /** 保留原文限定条件的属性值。 */
    private String value;

    /** 陈述性质，不代表人工审核结果。 */
    private StatementNature nature;

    /** 支持该条候选的原文依据，至少一项。 */
    private List<SourceEvidence> evidence;
}
