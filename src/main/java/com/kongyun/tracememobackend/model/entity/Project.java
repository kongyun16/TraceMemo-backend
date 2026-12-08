package com.kongyun.tracememobackend.model.entity;

import com.kongyun.tracememobackend.model.enums.ProjectStatusEnum;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Project {
    private Long id;

    private String projectName;

    private String description;

    private Long creatorId;

    private ProjectStatusEnum status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
