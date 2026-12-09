package com.kongyun.tracememobackend.model.req.project;

import com.kongyun.tracememobackend.model.enums.ReviewActionEnum;

import lombok.Data;

/** 提交用户打开页面时看到的事实版本，防止覆盖并发修改。 */
@Data
public class FactReviewRequest {
    private Long candidateId;

    /** 不传时沿用精确名称或已确认别名匹配，兼容已有调用。 */
    private com.kongyun.tracememobackend.model.enums.FactMatchModeEnum matchMode;

    /** 更新已有事项时为目标ID，撤销时为被撤销事项ID。 */
    private Long factId;

    private Integer expectedVersion;
    private ReviewActionEnum action;
    private String correctedValue;
    private String reason;
}
