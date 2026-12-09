package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 不可覆盖的报告版本，冻结正文及引用。 */
@Data
public class InvestigationReportVersion {
    private String reportId;
    private int version;
    private String title;
    private String contentJson;
    private String sourcesJson;
    private LocalDateTime createTime;
}
