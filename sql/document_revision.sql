-- 已有数据库执行一次；历史资料的哈希会在项目下一次导入时补齐。
ALTER TABLE source_document ADD COLUMN contentHash VARCHAR(64) NULL;
ALTER TABLE source_document ADD COLUMN documentGroupId BIGINT NULL;
ALTER TABLE source_document ADD COLUMN previousDocumentId BIGINT NULL;
ALTER TABLE source_document ADD COLUMN revisionNumber INT NOT NULL DEFAULT 1;
ALTER TABLE source_document ADD COLUMN revisionReason VARCHAR(1000) NULL;
CREATE INDEX idx_document_hash ON source_document(projectId,contentHash);
CREATE INDEX idx_document_group ON source_document(projectId,documentGroupId,revisionNumber);
