package com.kongyun.tracememobackend.ai.model;

import lombok.Data;

import java.util.List;

/** 模型只定位候选事项，最终值和来源由服务端提供。 */
@Data
public class ProjectQuestionMatch {
    private List<Long> factIds;
    private boolean ambiguous;
}
