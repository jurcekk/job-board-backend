-- M2: reference lists. Categories (for jobs) and industries (for companies) are fixed lists, filled here;
-- skills are created by the app the first time someone uses one.

CREATE TABLE categories (
    id   BIGINT       NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_categories_name UNIQUE (name)
);

CREATE TABLE industries (
    id   BIGINT       NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_industries_name UNIQUE (name)
);

-- A collation is the rule for comparing text. utf8mb4_0900_as_ci: "Java" and "JAVA" are equal
-- (ci = case-insensitive) but "é" and "e" are not (as = accent-sensitive). The UNIQUE constraint and
-- every WHERE name = ? follow this rule, so there can only be one "Java" skill, however it's typed.
CREATE TABLE skills (
    id   BIGINT      NOT NULL AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL COLLATE utf8mb4_0900_as_ci,
    PRIMARY KEY (id),
    CONSTRAINT uq_skills_name UNIQUE (name)
);

INSERT INTO categories (name) VALUES
    ('Software Development'),
    ('Data & Analytics'),
    ('IT Operations & Support'),
    ('Design & UX'),
    ('Product Management'),
    ('Marketing & Communications'),
    ('Sales & Business Development'),
    ('Customer Service'),
    ('Finance & Accounting'),
    ('Human Resources'),
    ('Legal'),
    ('Engineering & Manufacturing'),
    ('Healthcare'),
    ('Education & Training'),
    ('Logistics & Supply Chain'),
    ('Hospitality & Tourism');

INSERT INTO industries (name) VALUES
    ('Information Technology'),
    ('Financial Services'),
    ('Healthcare & Pharmaceuticals'),
    ('Manufacturing'),
    ('Retail & E-commerce'),
    ('Education'),
    ('Telecommunications'),
    ('Energy & Utilities'),
    ('Automotive'),
    ('Construction & Real Estate'),
    ('Transport & Logistics'),
    ('Media & Entertainment'),
    ('Hospitality & Tourism'),
    ('Consulting & Professional Services'),
    ('Public Sector & Non-profit');
