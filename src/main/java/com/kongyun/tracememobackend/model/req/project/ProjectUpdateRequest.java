package com.kongyun.tracememobackend.model.req.project;

import lombok.Data;

@Data
public class ProjectUpdateRequest {
    private Long id;

    private String projectName;

    private String description;
}
