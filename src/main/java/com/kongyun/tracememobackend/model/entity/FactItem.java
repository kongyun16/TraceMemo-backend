package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

/** 项目内唯一事实，currentVersionId为空表示无生效值。 */
@Data
public class FactItem {
    private Long id;

    private Long projectId;

    private String subject;

    private String attribute;

    private com.kongyun.tracememobackend.ai.model.FactType factType;

    private int version;

    private Long currentVersionId;

    private String value;

    private String sourceSnapshot;
}
