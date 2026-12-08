package com.kongyun.tracememobackend.model.req.project;
import lombok.Data;
@Data
public class DocumentTextRequest {
 private Long projectId;
 private String title;
 private String text;
}
