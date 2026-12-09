package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

/** 经审核确认的事项名称映射，同一表达在项目内只有一个归属。 */
@Data
public class FactAlias {
    private Long factId;
    private String subject;
    private String attribute;
}
