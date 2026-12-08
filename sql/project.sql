CREATE TABLE IF NOT EXISTS project (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    projectName VARCHAR(100) NOT NULL COMMENT '项目名称',
    description VARCHAR(1000) NULL COMMENT '项目简介',
    creatorId BIGINT NOT NULL COMMENT '创建用户',
    status VARCHAR(16) NOT NULL DEFAULT 'active' COMMENT 'active/archived',
    createTime DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_creatorId (creatorId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目';

CREATE TABLE IF NOT EXISTS project_member (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    projectId BIGINT NOT NULL,
    userId BIGINT NOT NULL,
    projectRole VARCHAR(16) NOT NULL DEFAULT 'member' COMMENT 'manager/member',
    createTime DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_project_user (projectId,userId),
    INDEX idx_user_project (userId,projectId),
    CONSTRAINT fk_member_project FOREIGN KEY (projectId) REFERENCES project(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目成员';
