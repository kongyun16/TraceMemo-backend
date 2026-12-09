package com.kongyun.tracememobackend.ai.model;

import lombok.Data;
import java.util.List;

@Data
public class ReviewResult {

    /** 可独立核对的候选事实，无结果时为空列表。 */
    private List<FactCandidate> candidates;

    /** 缺失信息、歧义或原文冲突等人工关注事项。 */
    private List<String> warnings;
}
