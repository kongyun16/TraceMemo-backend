package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

/** 不可变的确认版本，保留当时原文依据。 */
@Data
public class FactVersion {
    private Long id;

    private Long factId;

    private int version;

    private String value;

    private String sourceSnapshot;

    private Long operatorId;

    private String reason;

    private java.time.LocalDateTime createTime;
}
