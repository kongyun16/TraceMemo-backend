package com.kongyun.tracememobackend.model.vo;

/** 报告引用快照，源文件删除后仍保留当时依据。 */
public record InvestigationCitation(
        Long paragraphId,
        Long documentId,
        String title,
        int revisionNumber,
        int paragraphNumber,
        String content,
        boolean truncated) {}
