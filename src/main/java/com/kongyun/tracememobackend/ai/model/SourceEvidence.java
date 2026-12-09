package com.kongyun.tracememobackend.ai.model;

import lombok.Data;

@Data
public class SourceEvidence {

    /** 输入提供的原文段落ID。 */
    private Long paragraphId;

    /** 对应段落中连续且逐字一致的引用。 */
    private String quote;
}
