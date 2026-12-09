package com.kongyun.tracememobackend.model.vo;

/** 检索命中仅用于定位，报告引用仍须通过原文读取工具。 */
public record InvestigationSearchHit(
        Long documentId,
        String title,
        int revisionNumber,
        Long paragraphId,
        int paragraphNumber,
        String snippet) {}
