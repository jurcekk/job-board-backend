-- M3: uploaded files. The bytes live outside the database (a folder now, cloud storage later); this
-- table holds what we know about each file. storage_key is a random UUID: the name on disk never comes
-- from the client, so an upload called "../../etc/passwd" can't write anywhere it shouldn't.
CREATE TABLE stored_files (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    owner_account_id  BIGINT       NOT NULL,
    storage_key       CHAR(36)     NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type      VARCHAR(100) NOT NULL,
    size_bytes        BIGINT       NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_stored_files_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_stored_files_owner FOREIGN KEY (owner_account_id) REFERENCES accounts (id) ON DELETE CASCADE
);

-- The current CV and logo. ON DELETE SET NULL: if a file row is deleted, the profile simply has none.
ALTER TABLE users
    ADD COLUMN cv_file_id BIGINT NULL,
    ADD CONSTRAINT fk_users_cv_file FOREIGN KEY (cv_file_id) REFERENCES stored_files (id) ON DELETE SET NULL;

ALTER TABLE companies
    ADD COLUMN logo_file_id BIGINT NULL,
    ADD CONSTRAINT fk_companies_logo_file FOREIGN KEY (logo_file_id) REFERENCES stored_files (id) ON DELETE SET NULL;
