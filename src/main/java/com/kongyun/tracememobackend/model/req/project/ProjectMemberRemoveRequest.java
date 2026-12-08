package com.kongyun.tracememobackend.model.req.project;

import lombok.Data;

@Data
public class ProjectMemberRemoveRequest {
    private Long projectId;

    private Long userId;
}
