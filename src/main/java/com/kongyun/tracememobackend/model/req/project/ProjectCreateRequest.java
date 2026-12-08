package com.kongyun.tracememobackend.model.req.project;

import lombok.Data;

@Data
public class ProjectCreateRequest {
    private String projectName;

    private String description;
}
