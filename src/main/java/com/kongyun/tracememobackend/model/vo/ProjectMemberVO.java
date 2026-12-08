package com.kongyun.tracememobackend.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ProjectMemberVO {
    private Long id;

    private Long projectId;

    private Long userId;

    private String projectRole;

    private String userAccount;

    private String userName;

    private String userAvatar;

    private LocalDateTime createTime;
}
