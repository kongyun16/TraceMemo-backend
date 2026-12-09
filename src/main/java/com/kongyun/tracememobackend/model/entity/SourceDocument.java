package com.kongyun.tracememobackend.model.entity;
import lombok.Data;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kongyun.tracememobackend.model.enums.DocumentStatusEnum;
import java.time.LocalDateTime;
@Data
public class SourceDocument {
 private Long id;
 private Long projectId;
 private String title;
 private String fileType;
 @JsonIgnore
 private byte[] content;
 @JsonIgnore
 private String objectKey;
 private Long uploaderId;
 private DocumentStatusEnum status;
 private String failureReason;
 private LocalDateTime createTime;
}
