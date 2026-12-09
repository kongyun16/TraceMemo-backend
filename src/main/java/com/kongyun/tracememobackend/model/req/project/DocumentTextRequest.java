package com.kongyun.tracememobackend.model.req.project;

import lombok.Data;

/** 粘贴文本导入请求。 */
@Data
public class DocumentTextRequest {

    /** 所属项目ID。 */
    private Long projectId;

    /** 资料名称。 */
    private String title;

    /** 粘贴的完整正文。 */
    private String text;
}
