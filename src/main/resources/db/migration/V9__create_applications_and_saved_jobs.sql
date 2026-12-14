-- M6: applications and saved jobs.

CREATE TABLE job_applications (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    job_posting_id BIGINT      NOT NULL,
    user_id        BIGINT      NOT NULL,
    -- The CV sent with this application. A copy of the reference, not of the file: uploading a new CV
    -- later doesn't change what the company received. No ON DELETE: a file that an application still
    -- uses can't be deleted (the code keeps such files; the database makes sure).
    cv_file_id     BIGINT      NOT NULL,
    cover_letter   TEXT        NULL,
    status         VARCHAR(20) NOT NULL,
    applied_at     DATETIME(6) NOT NULL,
    reviewed_at    DATETIME(6) NULL,
    updated_at     DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    -- One application per user and job; re-applying after withdrawing reuses the row.
    CONSTRAINT uq_job_applications_job_user UNIQUE (job_posting_id, user_id),
    -- Jobs are only soft-deleted, so no cascade is needed; a user's hard delete (M7) removes their
    -- applications.
    CONSTRAINT fk_job_applications_job FOREIGN KEY (job_posting_id) REFERENCES job_postings (id),
    CONSTRAINT fk_job_applications_user FOREIGN KEY (user_id) REFERENCES users (account_id) ON DELETE CASCADE,
    CONSTRAINT fk_job_applications_cv FOREIGN KEY (cv_file_id) REFERENCES stored_files (id),
    CONSTRAINT ck_job_applications_status
        CHECK (status IN ('APPLIED', 'REVIEWED', 'ACCEPTED', 'REJECTED', 'WITHDRAWN'))
);
-- The unique index above starts with job_posting_id, so it serves a job's applications, but not a
-- user's list ("my applications", newest first). This one does.
CREATE INDEX idx_job_applications_user ON job_applications (user_id, applied_at);

CREATE TABLE saved_jobs (
    user_id        BIGINT      NOT NULL,
    job_posting_id BIGINT      NOT NULL,
    saved_at       DATETIME(6) NOT NULL,
    PRIMARY KEY (user_id, job_posting_id),
    CONSTRAINT fk_saved_jobs_user FOREIGN KEY (user_id) REFERENCES users (account_id) ON DELETE CASCADE,
    CONSTRAINT fk_saved_jobs_job FOREIGN KEY (job_posting_id) REFERENCES job_postings (id)
);
