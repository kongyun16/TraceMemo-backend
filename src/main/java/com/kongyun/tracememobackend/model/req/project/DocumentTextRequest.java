package com.kongyun.tracememobackend.model.req.project;

import lombok.Data;

/** 粘贴文本导入请求。 */
@Data
public class DocumentTextRequest {

    /** 所属项目ID。 */
    private Long projectId;

    /** 资料名称。 */
    private String title;

    /** 为空表示首次导入，否则创建该资料的后续修订。 */
    private Long previousDocumentId;

    /** 修订时必填。 */
    private String revisionReason;

    /** 粘贴的完整正文。 */
    private String text;
}
