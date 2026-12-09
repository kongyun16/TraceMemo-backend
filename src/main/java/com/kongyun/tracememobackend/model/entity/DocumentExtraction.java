package com.kongyun.tracememobackend.model.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kongyun.tracememobackend.ai.model.ReviewResult;
import com.kongyun.tracememobackend.model.enums.ExtractionStatusEnum;

import lombok.Data;

import java.time.LocalDateTime;

/** 保存模型提取结果，尚未经过人工审核。 */
@Data
public class DocumentExtraction {
    private Long documentId;
    @JsonIgnore private String attemptId;
    private ExtractionStatusEnum status;
    @JsonIgnore private String resultJson;
    private ReviewResult result;
    private String failureReason;
    private Long operatorId;
    private LocalDateTime updateTime;
}
