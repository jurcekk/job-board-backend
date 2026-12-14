-- M2: the company profile. All new columns may be empty: a company signs up with only a name and
-- fills in the rest later (a country and a description are required before publishing a job, M4).
ALTER TABLE companies
    ADD COLUMN description  TEXT         NULL,
    ADD COLUMN website_url  VARCHAR(255) NULL,
    ADD COLUMN industry_id  BIGINT       NULL,
    ADD COLUMN company_size VARCHAR(20)  NULL,
    ADD COLUMN city         VARCHAR(100) NULL,
    ADD COLUMN country      CHAR(2)      NULL,
    ADD CONSTRAINT fk_companies_industry FOREIGN KEY (industry_id) REFERENCES industries (id),
    ADD CONSTRAINT ck_companies_size
        CHECK (company_size IN ('S_1_10', 'S_11_50', 'S_51_200', 'S_201_500', 'S_501_1000', 'S_1000_PLUS'));
