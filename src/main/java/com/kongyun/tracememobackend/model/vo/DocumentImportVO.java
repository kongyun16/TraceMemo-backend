package com.kongyun.tracememobackend.model.vo;

import lombok.Data;

/** 重复导入直接返回已有资料，供前端提示并打开原记录。 */
@Data
public class DocumentImportVO {
    private Long documentId;
    private boolean duplicate;
    private int revisionNumber;
    private String title;
}
