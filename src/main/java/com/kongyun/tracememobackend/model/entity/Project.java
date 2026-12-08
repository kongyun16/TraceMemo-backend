package com.kongyun.tracememobackend.model.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Project {
    private Long id;

    private String projectName;

    private String description;

    private Long creatorId;

    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
