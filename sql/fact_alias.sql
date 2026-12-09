CREATE TABLE IF NOT EXISTS fact_alias (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 projectId BIGINT NOT NULL,
 factType VARCHAR(32) NOT NULL,
 subject VARCHAR(200) NOT NULL,
 attribute VARCHAR(100) NOT NULL,
 factId BIGINT NOT NULL,
 creatorId BIGINT NOT NULL,
 createTime DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE KEY uk_alias(projectId,subject,attribute,factType),
 INDEX idx_alias_fact(factId),
 FOREIGN KEY(factId) REFERENCES fact_item(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
