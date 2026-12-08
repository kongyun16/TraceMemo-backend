package com.kongyun.tracememobackend.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ProjectVO {
    private Long id;

    private String projectName;

    private String description;

    private Long creatorId;

    private String status;

    private String projectRole;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
