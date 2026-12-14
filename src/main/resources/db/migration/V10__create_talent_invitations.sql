-- M7: a company invites an (anonymous) candidate to apply to one of its jobs.
CREATE TABLE talent_invitations (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    job_posting_id BIGINT        NOT NULL,
    user_id        BIGINT        NOT NULL,
    message        VARCHAR(1000) NULL,
    status         VARCHAR(20)   NOT NULL,
    created_at     DATETIME(6)   NOT NULL,
    responded_at   DATETIME(6)   NULL,
    PRIMARY KEY (id),
    -- Once per job and candidate, whatever the answer: a declined invitation can't be sent again.
    CONSTRAINT uq_talent_invitations_job_user UNIQUE (job_posting_id, user_id),
    CONSTRAINT fk_talent_invitations_job FOREIGN KEY (job_posting_id) REFERENCES job_postings (id),
    CONSTRAINT fk_talent_invitations_user FOREIGN KEY (user_id) REFERENCES users (account_id) ON DELETE CASCADE,
    CONSTRAINT ck_talent_invitations_status CHECK (status IN ('PENDING', 'APPLIED', 'DECLINED'))
);
CREATE INDEX idx_talent_invitations_user ON talent_invitations (user_id, created_at);
