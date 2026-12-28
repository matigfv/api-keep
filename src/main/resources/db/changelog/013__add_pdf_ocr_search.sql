--liquibase formatted sql

--changeset matigfv:13-content-mediumtext
ALTER TABLE files MODIFY COLUMN content MEDIUMTEXT NULL;
--rollback ALTER TABLE files MODIFY COLUMN content TEXT NULL;

--changeset matigfv:13-ocr-status
ALTER TABLE files ADD COLUMN ocr_status VARCHAR(16) NULL;
--rollback ALTER TABLE files DROP COLUMN ocr_status;

--changeset matigfv:13-content-fulltext
CREATE FULLTEXT INDEX idx_files_content_fulltext ON files (content);
--rollback DROP INDEX idx_files_content_fulltext ON files;
