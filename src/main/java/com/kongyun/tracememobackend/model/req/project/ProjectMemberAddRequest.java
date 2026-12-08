package com.kongyun.tracememobackend.model.req.project;

import lombok.Data;

@Data
public class ProjectMemberAddRequest {
    private Long projectId;

    private String userAccount;
}
