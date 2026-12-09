package com.kongyun.tracememobackend.model.req.project;

import com.kongyun.tracememobackend.model.enums.ReviewActionEnum;

import lombok.Data;

/** 提交用户打开页面时看到的事实版本，防止覆盖并发修改。 */
@Data
public class FactReviewRequest {
    private Long candidateId;
    private Long factId;
    private Integer expectedVersion;
    private ReviewActionEnum action;
    private String correctedValue;
    private String reason;
}
