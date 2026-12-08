package com.kongyun.tracememobackend.model.entity;
import lombok.Data;
@Data
public class SourceParagraph {
 private Long id;
 private Long documentId;
 private int paragraphNumber;
 private String content;
}
