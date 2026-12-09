ALTER TABLE project_chat_message ADD COLUMN toolEventsJson MEDIUMTEXT NULL;
ALTER TABLE project_chat_message ADD COLUMN elapsedMillis BIGINT NULL;
ALTER TABLE project_chat_message ADD COLUMN inputTokens INT NULL;
ALTER TABLE project_chat_message ADD COLUMN outputTokens INT NULL;
