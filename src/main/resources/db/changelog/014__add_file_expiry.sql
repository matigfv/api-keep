--liquibase formatted sql

--changeset matigfv:14-file-expires-on
ALTER TABLE files ADD COLUMN expires_on DATE NULL;
--rollback ALTER TABLE files DROP COLUMN expires_on;
