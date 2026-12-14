-- M5: job search.

-- 1. Salaries are entered per hour, month or year. To compare or sort them, each job also gets its maximum
--    per year: HOUR x 2080 (40 hours x 52 weeks), MONTH x 12. A GENERATED column: MySQL computes it on every
--    INSERT and UPDATE, and nobody can write it by hand, so it can never disagree with the salary.
--    (The same factors are in SalaryPeriod.java, which converts the searcher's minimum.)
--    DECIMAL(14,2): the largest hourly salary (DECIMAL(10,2)) x 2080 needs 12 digits before the point.
ALTER TABLE job_postings
    ADD COLUMN salary_max_per_year DECIMAL(14,2)
        AS (CASE salary_period
                WHEN 'HOUR' THEN salary_max * 2080
                WHEN 'MONTH' THEN salary_max * 12
                ELSE salary_max
            END) STORED;

-- 2. Indexes for the search. Every public search filters on status, deleted_at and expiration_date and
--    sorts by published_at (newest first), so one index covers the filter and the order.
CREATE INDEX idx_job_postings_public ON job_postings (status, deleted_at, published_at);
-- "Jobs in Germany" and "jobs in Berlin, Germany" both use this one (an index serves any prefix of its columns).
CREATE INDEX idx_job_postings_location ON job_postings (country, city);
CREATE INDEX idx_job_postings_salary ON job_postings (salary_max_per_year);
-- No indexes on work_mode, employment_type or experience_level: with only 3-5 values each, an index would
-- still point at a large share of the rows, and MySQL would rather read the table.
-- company_id and category_id already have indexes: MySQL creates one for every foreign key.
