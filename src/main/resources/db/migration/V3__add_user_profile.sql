-- M2: the job seeker's profile. ALTER TABLE changes a table that may already hold data, so a new
-- NOT NULL column needs a value for the rows that are already there.
ALTER TABLE users
    ADD COLUMN public_id      CHAR(36)     NULL AFTER account_id,
    ADD COLUMN headline       VARCHAR(150) NULL,
    ADD COLUMN bio            TEXT         NULL,
    ADD COLUMN phone          VARCHAR(30)  NULL,
    ADD COLUMN city           VARCHAR(100) NULL,
    ADD COLUMN country        CHAR(2)      NULL,
    ADD COLUMN profile_public BOOLEAN      NOT NULL DEFAULT FALSE;

-- public_id: a random UUID that talent search shows instead of the account id (M7), so nobody can
-- guess other ids or link a profile to its account. Existing users get one first, then the column
-- becomes required and unique.
-- Not MySQL's UUID(): it is time-based (version 1), so ids made close together look alike and can be
-- guessed. Java's UUID.randomUUID() is random (version 4); this builds the same kind from random bytes,
-- with the version digit "4" and a variant digit of 8, 9, a or b.
UPDATE users
SET public_id = LOWER(CONCAT(
        HEX(RANDOM_BYTES(4)), '-',
        HEX(RANDOM_BYTES(2)), '-',
        '4', SUBSTR(HEX(RANDOM_BYTES(2)), 2), '-',
        HEX(8 + FLOOR(RAND() * 4)), SUBSTR(HEX(RANDOM_BYTES(2)), 2), '-',
        HEX(RANDOM_BYTES(6))))
WHERE public_id IS NULL;
ALTER TABLE users
    MODIFY COLUMN public_id CHAR(36) NOT NULL,
    ADD CONSTRAINT uq_users_public_id UNIQUE (public_id);

-- Many-to-many: a user has many skills, and a skill belongs to many users. A "join table" holds one
-- row per pair. The pair is the primary key, so the same skill can't be added twice.
CREATE TABLE user_skills (
    user_id  BIGINT NOT NULL,
    skill_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, skill_id),
    CONSTRAINT fk_user_skills_user FOREIGN KEY (user_id) REFERENCES users (account_id) ON DELETE CASCADE,
    CONSTRAINT fk_user_skills_skill FOREIGN KEY (skill_id) REFERENCES skills (id)
);
