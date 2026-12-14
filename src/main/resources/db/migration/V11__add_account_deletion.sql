-- M7: deleting an account.
-- A user is deleted for real (rows cascade away), so users need no new column.
-- A company is only marked deleted: its jobs and its applicants' history stay. Its login is made unusable:
-- the email is replaced with a placeholder and the password hash is cleared, so password_hash may now be NULL.
ALTER TABLE accounts
    ADD COLUMN deleted_at DATETIME(6) NULL,
    MODIFY password_hash VARCHAR(100) NULL;

ALTER TABLE companies
    ADD COLUMN deleted_at DATETIME(6) NULL;
