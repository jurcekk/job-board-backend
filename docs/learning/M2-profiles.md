# M2 — Profiles

**Goal of M2:** job seekers and companies can fill in their profiles. Users get a headline, bio, phone, location,
a public/private switch, skills, work experience and education; companies get a description, website, industry,
size and location. Fixed reference lists (job categories, industries) are seeded by Flyway, and skills grow as
people use them.

**What exists after M2** (new or changed files only):

```
src/main/resources/db/migration/
├── V2__create_reference_lists.sql        categories + industries (seeded), skills
├── V3__add_user_profile.sql              ALTER users (profile columns, public_id), user_skills
├── V4__create_experiences_and_educations.sql
└── V5__add_company_profile.sql           ALTER companies (profile columns, industry, size)
src/main/java/com/jobboard/
├── reference/   Category, Industry, Skill (+ repositories), SkillService, ReferenceController, ReferenceItem
├── user/        User (+ profile fields, skills), WorkExperience, Education (+ repositories),
│                UserService, UserHistoryService, UserController, WorkExperienceController, EducationController,
│                request/response records
├── company/     Company (+ profile fields), CompanySize, CompanyService, CompanyController, records
└── common/
    ├── Text.java                     trimToNull(), countryCode()
    └── validation/                   @EuCountry, @ValidDateRange + DateRange
```

| Who | Endpoint |
|---|---|
| Anyone | `GET /api/v1/categories`, `GET /api/v1/industries`, `GET /api/v1/skills?q=ja` |
| USER | `GET/PUT /api/v1/users/me`, `PUT /api/v1/users/me/skills` |
| USER | `GET/POST /api/v1/users/me/experiences`, `PUT/DELETE /api/v1/users/me/experiences/{id}` (same for `educations`) |
| COMPANY | `GET/PUT /api/v1/companies/me` |

---

## 1. Relationships: the four shapes

| Shape | Example | In the database | In Java |
|---|---|---|---|
| one-to-one | account ↔ user | `users.account_id` is PK **and** FK | `@MapsId @OneToOne Account account` (M1) |
| many-to-one | many companies → one industry | `companies.industry_id` FK | `@ManyToOne Industry industry` |
| one-to-many | one user → many work experiences | `work_experiences.user_id` FK | `@ManyToOne User user` on the *many* side |
| many-to-many | users ↔ skills | a **join table** `user_skills (user_id, skill_id)` | `@ManyToMany @JoinTable(...) Set<Skill> skills` |

- **The foreign key always lives on the "many" side.** One-to-many and many-to-one are the same relationship seen
  from opposite ends.
- **Many-to-many needs a third table**: one row per (user, skill) pair. The pair is its primary key, so the same skill
  can't be added twice. `@JoinTable` tells Hibernate the table and column names.
- **A `Set`, not a `List`, for `@ManyToMany`:** a skill is either there or not, and with a Set Hibernate can insert or
  delete single rows instead of rewriting the whole list.
- **No `List<WorkExperience>` on `User` — on purpose.** You *can* map the "one" side too
  (`@OneToMany(mappedBy = "user")`), but then Hibernate loads and manages the collection behind your back. Here the
  rows are always read with an explicit query ("this user's, newest first"), which is easier to follow.

## 2. Lazy loading and where responses are built

Every relationship here is **LAZY**: `user.getSkills()` returns a placeholder, and the SQL runs the first time you
touch it. That needs an open database session — and with `open-in-view: false`, the session closes when the
`@Transactional` service method returns. So services build the response record **inside** the transaction:

```java
@Transactional(readOnly = true)
public UserProfileResponse getProfile(Long accountId) {
    return toResponse(find(accountId));   // reads account, skills, experiences, educations here
}
```
Returning the entity and mapping it in the controller would throw `LazyInitializationException`.
(Why not just make everything EAGER? Then *every* load of a user drags skills, account etc. along, even when nobody
needs them. LAZY + "load what this response needs" scales; M5 covers fetch joins for lists.)

## 3. Migrations that change existing tables

`V1` is never edited; `V3` and `V5` **alter** the tables instead:
```sql
ALTER TABLE users ADD COLUMN headline VARCHAR(150) NULL, ...;
```
- A new **nullable** column is easy: existing rows get `NULL`.
- A new **NOT NULL** column needs a value for the rows already there. `public_id` is done in three moves:
  add it as `NULL` → fill every row → `MODIFY ... NOT NULL` + `UNIQUE`.
- Tests always start from an empty database, so they never run that "fill existing rows" `UPDATE`. I checked it by
  hand: a throwaway MySQL container, V1, two inserted users, then V2 and V3.
- That check found a real problem: MySQL's `UUID()` is **time-based** (version 1). Ids made in the same second look
  almost the same and can be guessed — the opposite of what `public_id` is for. The migration now builds random
  **version-4** UUIDs from `RANDOM_BYTES()`, like Java's `UUID.randomUUID()`. Because V3 hadn't run anywhere
  real yet, fixing the file was still allowed.

## 4. Text comparison: collations

A **collation** is the rule MySQL uses to compare and sort text. The `skills.name` column uses
`utf8mb4_0900_as_ci`: **c**ase-**i**nsensitive, **a**ccent-**s**ensitive.
- `WHERE name = 'JAVA'` finds `Java`, and `UNIQUE (name)` refuses a second `java`. No `LOWER()` needed, and the
  index still works.
- `Résumé` and `Resume` stay different skills.
- `SkillService.findOrCreate` therefore just asks the database `findByName(name)` for each name and creates the
  missing ones; the first spelling wins. Java and MySQL can't disagree about what "the same name" means, because
  only MySQL decides.

## 5. Reference data

- **Seeded by Flyway** (`INSERT INTO categories ...` in V2): every database — dev, test, CI, production — has the
  same lists, created the same way.
- `@Immutable` on `Category` and `Industry`: Hibernate never writes them and skips checking them for changes.
- The API tests empty all tables before each test — except `categories` and `industries`, which are part of the
  schema's content, not test data.
- `ReferenceController` talks to repositories directly. A service layer that only forwards calls adds nothing;
  add one when there are rules.
- Spring Data **derived queries** do more than `findBy`:

  | Method | SQL |
  |---|---|
  | `findAllByOrderByNameAsc()` | `ORDER BY name` |
  | `findTop20ByNameStartingWithOrderByNameAsc(q)` | `WHERE name LIKE 'q%' ... LIMIT 20` (with `%` and `_` in `q` escaped) |
  | `findAllByUserAccountIdOrderByStartDateDescIdDesc(id)` | `WHERE user_id = ? ORDER BY start_date DESC, id DESC` (walks `user.accountId`) |
  | `findByIdAndUserAccountId(id, accountId)` | `WHERE id = ? AND user_id = ?` |
  | `countByUserAccountId(id)` | `SELECT COUNT(*) ... WHERE user_id = ?` |

## 6. Ownership: "not yours" looks like "doesn't exist"

```java
experiences.findByIdAndUserAccountId(id, accountId)
        .orElseThrow(() -> new NotFoundException("Work experience " + id + " not found."));
```
The ownership check is **part of the query**: someone else's row is simply not found → **404**. Not 403: a 403 would
confirm that id 17 exists and belongs to someone. The account id always comes from the token, never from the request.

## 7. PUT replaces the whole thing

`PUT /users/me` and `PUT /companies/me` send the **complete** profile:
- a field that's missing or blank is **cleared** (`Text.trimToNull` turns `""` and `"   "` into `NULL`, so "empty"
  has one meaning in the database);
- `profilePublic` is a required `Boolean` (not `boolean`), so leaving it out is an error instead of silently making a
  profile private;
- country codes are accepted in any case and stored upper-case (`"si"` → `"SI"`).
(The alternative, `PATCH` with only the changed fields, needs a way to tell "not sent" from "set to null". PUT keeps
the rules simple.)

## 8. Validation, level 2

| Rule | Where | Example |
|---|---|---|
| Built-in | on a field | `@Size(max = 150)`, `@PastOrPresent LocalDate startDate`, `@Pattern(regexp = "https?://\\S+")` |
| Inside a list | on the type argument | `List<@NotBlank @Size(max = 50) String> skills` → error on field `skills[1]` |
| Custom, one field | your own annotation + validator | `@EuCountry` — one of 27 ISO codes |
| Custom, whole object | annotation on the record | `@ValidDateRange` compares `startDate` and `endDate`, reports on `endDate` |

The records that use `@ValidDateRange` implement a tiny interface `DateRange` (`startDate()`, `endDate()`), so one
validator works for both work experience and education. The database repeats the rule with
`CHECK (end_date IS NULL OR end_date >= start_date)`.

An enum in JSON (`"companySize": "HUGE"`) or a date in the wrong format (`"01.03.2022"`) can't even be turned into
the record, so Spring answers 400 before validation runs.

## 9. Things that went wrong (and what they teach)

| What happened | Lesson |
|---|---|
| `isSorted()` failed: "elements are not mutually comparable" | JSON values come back as plain `Object`s. Convert first: `.convertTo(InstanceOfAssertFactories.list(String.class))`. |
| A shell script ran nothing: `command not found: docker exec -i ...` | zsh doesn't split `$VAR` into words the way bash does. Use a shell function instead of a command in a variable. |
| MySQL `UUID()` values looked almost identical | Version-1 UUIDs are time-based, not random. Use random (version 4) where ids must not be guessable. |

---

## Cheat sheet

```bash
B=http://localhost:8080/api/v1; T='Authorization: Bearer <accessToken>'
curl $B/industries
curl -X PUT $B/users/me -H "$T" -H 'Content-Type: application/json' \
     -d '{"firstName":"Anna","lastName":"Novak","headline":"Backend developer","country":"SI","profilePublic":true}'
curl -X PUT $B/users/me/skills -H "$T" -H 'Content-Type: application/json' -d '{"skills":["Java","Spring Boot"]}'
curl -X POST $B/users/me/experiences -H "$T" -H 'Content-Type: application/json' \
     -d '{"jobTitle":"Developer","companyName":"Acme","startDate":"2022-03-01"}'
curl $B/skills?q=ja
```

**Next — M3 Files:** a `StorageService` interface with a local-folder implementation, CV upload/download for users
(PDF, max 5 MB) and logo upload for companies (PNG/JPEG/WebP, max 2 MB, publicly readable).
