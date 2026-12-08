package com.kongyun.tracememobackend.model.req.project;

import lombok.Data;

@Data
public class ProjectMemberRoleRequest {
    private Long projectId;

    private Long userId;

    private String projectRole;
}
