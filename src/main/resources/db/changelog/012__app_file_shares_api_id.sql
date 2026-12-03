--liquibase formatted sql

--changeset matigfv:12
ALTER TABLE app_file_shares ADD COLUMN api_id BIGINT NULL;
ALTER TABLE app_file_shares MODIFY COLUMN api_name VARCHAR(100) NULL;
ALTER TABLE app_file_shares ADD CONSTRAINT uq_app_file_shares_api_id UNIQUE (file_id, api_id);
CREATE INDEX idx_app_file_shares_api_id ON app_file_shares (api_id);
