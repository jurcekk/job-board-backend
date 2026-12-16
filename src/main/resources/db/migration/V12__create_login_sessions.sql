-- Logins that can be renewed and ended: one row for each browser or device someone is logged in on.
-- The short-lived access token (a JWT) names its row in the claim "sid", so ending the row ends the login at once.
-- The long-lived refresh token is stored only as a SHA-256 hash, like the email links in account_tokens.
-- Each renewal replaces it; the one before is kept in previous_token_hash, so that using it again
-- (a sign that someone copied it) can end the whole login.
CREATE TABLE login_sessions (
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    account_id          BIGINT      NOT NULL,
    refresh_token_hash  VARCHAR(64) NOT NULL,
    previous_token_hash VARCHAR(64) NULL,
    expires_at          DATETIME(6) NOT NULL,
    created_at          DATETIME(6) NOT NULL,
    last_used_at        DATETIME(6) NOT NULL,
    ended_at            DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_login_sessions_refresh_token_hash UNIQUE (refresh_token_hash),
    -- MySQL allows any number of NULLs in a UNIQUE column, so new logins don't clash.
    CONSTRAINT uq_login_sessions_previous_token_hash UNIQUE (previous_token_hash),
    CONSTRAINT fk_login_sessions_account FOREIGN KEY (account_id) REFERENCES accounts (id) ON DELETE CASCADE
);
