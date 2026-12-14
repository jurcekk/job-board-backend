-- M4: job postings. A company owns many jobs (company_id). Jobs are never really deleted: deleted_at is
-- set instead ("soft delete"), so applications (M6) keep pointing at a row that still exists.
CREATE TABLE job_postings (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    company_id       BIGINT        NOT NULL,
    title            VARCHAR(150)  NOT NULL,
    -- Markdown, up to 20,000 Java chars, which is at most 60,000 bytes in utf8mb4. TEXT (65,535 bytes)
    -- would just fit; MEDIUMTEXT (16 MB) leaves room if the limit ever grows.
    description      MEDIUMTEXT    NOT NULL,
    work_mode        VARCHAR(20)   NOT NULL,
    employment_type  VARCHAR(20)   NOT NULL,
    experience_level VARCHAR(20)   NOT NULL,
    category_id      BIGINT        NOT NULL,
    -- DECIMAL, never FLOAT/DOUBLE, for money: 0.1 + 0.2 must be exactly 0.3.
    salary_min       DECIMAL(10,2) NOT NULL,
    salary_max       DECIMAL(10,2) NOT NULL,
    salary_currency  CHAR(3)       NOT NULL,
    salary_period    VARCHAR(10)   NOT NULL,
    city             VARCHAR(100)  NULL,
    country          CHAR(2)       NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    expiration_date  DATE          NOT NULL,
    published_at     DATETIME(6)   NULL,
    deleted_at       DATETIME(6)   NULL,
    created_at       DATETIME(6)   NOT NULL,
    updated_at       DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_job_postings_company FOREIGN KEY (company_id) REFERENCES companies (account_id),
    CONSTRAINT fk_job_postings_category FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT ck_job_postings_salary CHECK (salary_min > 0 AND salary_min <= salary_max),
    CONSTRAINT ck_job_postings_currency CHECK (salary_currency = 'EUR'),
    CONSTRAINT ck_job_postings_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED')),
    CONSTRAINT ck_job_postings_work_mode CHECK (work_mode IN ('ON_SITE', 'HYBRID', 'REMOTE')),
    CONSTRAINT ck_job_postings_salary_period CHECK (salary_period IN ('HOUR', 'MONTH', 'YEAR')),
    CONSTRAINT ck_job_postings_employment_type
        CHECK (employment_type IN ('FULL_TIME', 'PART_TIME', 'CONTRACT', 'TEMPORARY', 'INTERNSHIP')),
    CONSTRAINT ck_job_postings_experience_level
        CHECK (experience_level IN ('ENTRY', 'JUNIOR', 'MID', 'SENIOR', 'LEAD')),
    -- On-site and hybrid jobs happen somewhere: they need a city. The API checks this too; the database
    -- is the last line of defense.
    CONSTRAINT ck_job_postings_city CHECK (work_mode = 'REMOTE' OR city IS NOT NULL)
);

-- Many-to-many, like user_skills. Removing a job's row (never happens: soft delete) would remove its links.
CREATE TABLE job_posting_skills (
    job_posting_id BIGINT NOT NULL,
    skill_id       BIGINT NOT NULL,
    PRIMARY KEY (job_posting_id, skill_id),
    CONSTRAINT fk_job_posting_skills_job FOREIGN KEY (job_posting_id) REFERENCES job_postings (id) ON DELETE CASCADE,
    CONSTRAINT fk_job_posting_skills_skill FOREIGN KEY (skill_id) REFERENCES skills (id)
);
