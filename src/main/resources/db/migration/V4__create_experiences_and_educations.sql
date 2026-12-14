-- M2: one-to-many. A user has many work experiences and many educations; each row points to its
-- user with user_id. Deleting the user deletes them too (ON DELETE CASCADE).
-- The CHECK constraints repeat the Java rule "the end can't be before the start", as a last line of defense.

CREATE TABLE work_experiences (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    user_id      BIGINT       NOT NULL,
    job_title    VARCHAR(150) NOT NULL,
    company_name VARCHAR(150) NOT NULL,
    start_date   DATE         NOT NULL,
    end_date     DATE         NULL,
    description  TEXT         NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_work_experiences_user FOREIGN KEY (user_id) REFERENCES users (account_id) ON DELETE CASCADE,
    CONSTRAINT ck_work_experiences_dates CHECK (end_date IS NULL OR end_date >= start_date)
);

CREATE TABLE educations (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    user_id        BIGINT       NOT NULL,
    school         VARCHAR(150) NOT NULL,
    degree         VARCHAR(150) NULL,
    field_of_study VARCHAR(150) NULL,
    start_date     DATE         NOT NULL,
    end_date       DATE         NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_educations_user FOREIGN KEY (user_id) REFERENCES users (account_id) ON DELETE CASCADE,
    CONSTRAINT ck_educations_dates CHECK (end_date IS NULL OR end_date >= start_date)
);
