package com.kongyun.tracememobackend.model.vo;

import com.kongyun.tracememobackend.model.entity.FactItem;

import lombok.Data;

/** 规则推荐只提供参考，实际关联必须经审核人确认。 */
@Data
public class FactMatchVO {
    private FactItem fact;
    private int score;
    private String reason;
    private boolean exact;
}
