-- M1: login accounts, one-time email tokens, and the two kinds of profile.
-- Flyway runs this file once, in order with the other V<n>__*.sql files, and records it in flyway_schema_history.
-- Never edit a migration after it has run anywhere: add a new V<n+1> file instead.

-- One row per login, for both job seekers (USER) and companies (COMPANY).
CREATE TABLE accounts (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    email          VARCHAR(254) NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    email_verified BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_accounts_email UNIQUE (email),
    CONSTRAINT ck_accounts_role CHECK (role IN ('USER', 'COMPANY'))
);

-- Links sent by email (verify email, reset password). Only a SHA-256 hash of the token is stored,
-- so someone who reads the database still can't use the links.
CREATE TABLE account_tokens (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    account_id  BIGINT      NOT NULL,
    type        VARCHAR(30) NOT NULL,
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  DATETIME(6) NOT NULL,
    used_at     DATETIME(6) NULL,
    created_at  DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_account_tokens_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_account_tokens_account FOREIGN KEY (account_id) REFERENCES accounts (id) ON DELETE CASCADE,
    CONSTRAINT ck_account_tokens_type CHECK (type IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET'))
);

-- Job seeker profile. Its primary key IS the account id (1:1), so no separate id is needed.
-- More profile columns arrive in M2. Deleting the account deletes the user (hard delete).
CREATE TABLE users (
    account_id BIGINT       NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name  VARCHAR(100) NOT NULL,
    PRIMARY KEY (account_id),
    CONSTRAINT fk_users_account FOREIGN KEY (account_id) REFERENCES accounts (id) ON DELETE CASCADE
);

-- Company profile, also 1:1 with its account. No cascade: companies are only soft-deleted (M7),
-- so the database refuses to delete an account that still has a company.
CREATE TABLE companies (
    account_id BIGINT       NOT NULL,
    name       VARCHAR(200) NOT NULL,
    PRIMARY KEY (account_id),
    CONSTRAINT fk_companies_account FOREIGN KEY (account_id) REFERENCES accounts (id)
);
