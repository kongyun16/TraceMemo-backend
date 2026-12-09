package com.kongyun.tracememobackend.model.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kongyun.tracememobackend.model.enums.ToolCallStatusEnum;

import lombok.Data;

/** 沿用工具名称、参数与结果消息结构，并补充耗时和状态。 */
@Data
public class ToolCallTrace {
    private int sequence;
    private String name;
    private String label;
    private Object arguments;
    private String result;
    private ToolCallStatusEnum status;
    private Long elapsedMillis;
    @JsonIgnore private long startedNanos;
}
