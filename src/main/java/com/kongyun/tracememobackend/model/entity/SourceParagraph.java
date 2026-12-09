package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

/** 资料解析后的原文段落，供展示和来源定位。 */
@Data
public class SourceParagraph {

    /** 段落ID。 */
    private Long id;

    /** 所属资料ID。 */
    private Long documentId;

    /** 段落顺序，从1开始。 */
    private int paragraphNumber;

    /** 段落原文。 */
    private String content;
}
