--liquibase formatted sql

--changeset matigfv:15
CREATE TABLE connection_shares (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    connection_id BIGINT      NOT NULL,
    file_id       BIGINT      NOT NULL,
    permission    VARCHAR(20) NOT NULL,
    created_by    BIGINT      NOT NULL,
    created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_connection_shares_file FOREIGN KEY (file_id) REFERENCES files (id) ON DELETE CASCADE,
    CONSTRAINT chk_connection_shares_permission CHECK (permission IN ('READ', 'READ_WRITE')),
    CONSTRAINT uq_connection_shares UNIQUE (connection_id, file_id)
);
--rollback DROP TABLE connection_shares;
