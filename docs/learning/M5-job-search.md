# M5 — Job search

**Goal of M5:** anyone can search the public jobs with any combination of filters, page through the results and
sort them by newest or by salary — and the search stays fast as the data grows.

**What exists after M5** (new or changed files only):

```
src/main/resources/db/migration/V8__add_job_search_support.sql   salary_max_per_year (generated) + 3 indexes
src/main/java/com/jobboard/common/PageResponse.java   one page of results: content, page, size, totals
src/main/java/com/jobboard/job/
├── JobSearchRequest.java   the query parameters of GET /jobs, as one validated record
├── JobSpecs.java           the search's building blocks (JPA Specifications)
├── JobSort.java            NEWEST / SALARY
├── SalaryPeriod.java       now knows how many of it make a year
└── JobPostingRepository    + JpaSpecificationExecutor, + @EntityGraph against N+1
src/main/java/com/jobboard/dev/DevDataSeeder.java   sample data for local development
```

---

## 1. One endpoint, many optional filters

```
GET /api/v1/jobs?q=java&country=DE&workMode=HYBRID&skills=Java&skills=Docker
                &minSalary=5000&salaryPeriod=MONTH&sort=SALARY&page=0&size=20
```
Every filter is optional and they combine with AND. Spring fills a record from the query parameters:
```java
@GetMapping("/jobs")
public PageResponse<JobSummary> search(@Valid @ModelAttribute JobSearchRequest filters)

public record JobSearchRequest(@Size(max = 100) String q, @EuCountry String country, ..., WorkMode workMode,
                               @Size(max = 10) List<@NotBlank String> skills, ...,
                               @Min(0) Integer page, @Min(1) @Max(50) Integer size, JobSort sort) { }
```
- Names match: `?country=DE` → `country`. A repeated parameter (`skills=Java&skills=Docker`) becomes a list.
- `Integer`, not `int`: a missing parameter is `null`, and the service picks the default (page 0, size 20).
- `size` has a maximum. Without one, `?size=1000000` would ask the database for everything at once.
- `workMode=MOON` can't even be converted, so Spring can't build the record and the other rules aren't checked yet:
  the answer lists only `{"field": "workMode", "message": "has an invalid value"}`.

## 2. JPA Specifications: queries built from pieces

With 11 optional filters there are 2¹¹ = 2048 combinations — far too many hand-written queries. A **Specification**
is one condition, written with the JPA Criteria API (Java objects instead of a query string):
```java
static Specification<JobPosting> isPublic(LocalDate today) {
    return (job, query, cb) -> cb.and(
            cb.equal(job.get("status"), JobStatus.PUBLISHED),
            cb.isNull(job.get("deletedAt")),
            cb.greaterThanOrEqualTo(job.get("expirationDate"), today));
}
```
`job` is the row ("root"), `cb` builds conditions. `JobSpecs.matching(...)` adds a piece for each filter that was sent
and joins them: `Specification.allOf(specs)`. The repository runs it with paging:
`jobs.findAll(spec, pageable)` (from `JpaSpecificationExecutor`).

Three pieces worth a closer look:
- **Text search** — `title LIKE '%java%' OR description LIKE '%java%'`. In LIKE, `%` and `_` are wildcards, so a search
  for `100%` would match every job; `escapeLike` turns them into plain characters. The table's collation
  (`utf8mb4_0900_ai_ci`) makes it ignore case and accents. A LIKE starting with `%` can't use an index — fine for
  thousands of jobs; a search engine comes after the MVP.
- **Skills** — "has ALL these skills" is one `EXISTS (subquery)` per skill. Not a JOIN on the main query: a join would
  return each job once per matching skill.
- **Salary** — see the next section.

## 3. Comparing salaries in different periods: a generated column

Jobs give salaries per hour, month or year. "At least 60,000 a year" must find a job paying 5,500 a month. V8 adds:
```sql
ALTER TABLE job_postings ADD COLUMN salary_max_per_year DECIMAL(14,2)
    AS (CASE salary_period WHEN 'HOUR' THEN salary_max * 2080 WHEN 'MONTH' THEN salary_max * 12
        ELSE salary_max END) STORED;
```
- A **generated column**: MySQL computes it on every INSERT and UPDATE; nobody can write it, so it can't go stale.
  `STORED` keeps it on disk, so it can be indexed and sorted on.
- Hibernate maps it read-only: `@Column(insertable = false, updatable = false)`.
- The searcher's minimum is converted with the same factors (`SalaryPeriod.toYearly`). Two copies of the factors —
  a comment in each place points to the other.

## 4. Paging and sorting

```java
PageRequest.of(page, size, Sort.by(desc("publishedAt"), desc("id")))
```
- Spring Data adds `LIMIT 20 OFFSET 40` and, when needed, a `SELECT COUNT(*)` for the totals.
- **Always end the order with something unique** (the id). Two jobs published in the same microsecond could otherwise
  swap places between two requests, and one would show up on two pages while another is skipped.
- Only fixed orders (`JobSort.NEWEST`, `SALARY`) — clients can't sort by an unindexed column or a field we'd rather not
  expose.
- We return our own `PageResponse<T>` record, not Spring's `Page`: the JSON is small and stable.
  ```json
  {"content": [...], "page": 0, "size": 20, "totalElements": 165, "totalPages": 9}
  ```

## 5. The N+1 problem

Each `JobSummary` shows the job's company and category. Both are `LAZY`, so before the fix:
```
SELECT ... FROM job_postings WHERE ... LIMIT 20      -- 1 query for the page
SELECT ... FROM companies WHERE account_id = ?       -- + 1 per job: the company
SELECT ... FROM categories WHERE id = ?              -- + 1 per job: the category
```
For 5 jobs from 5 companies the test counted **11 statements**; a full page of 20 jobs from different companies could
take over 30. (Hibernate remembers what it already loaded in this request, so a company or category shared by several
jobs is fetched once.) The fix:
```java
@Override
@EntityGraph(attributePaths = {"company", "category"})
Page<JobPosting> findAll(Specification<JobPosting> spec, Pageable pageable);
```
An **entity graph** tells Hibernate to load those associations in the same SELECT, with a JOIN. Now it's **1
statement** (+1 `COUNT(*)` when a page is full; on a first page with fewer rows than its size, Spring Data already knows
the total and skips it). Joining is safe with paging here because each job has exactly one company and one category —
fetching a *collection* (like skills) the same way would multiply the rows and break `LIMIT`.

`JobSearchQueryCountTests` counts the statements with Hibernate's statistics
(`hibernate.generate_statistics=true` in the test settings), so the problem can't creep back unnoticed.

## 6. Indexes, and how to check them

An index is a sorted copy of some columns that points to the rows — like the index at the back of a book. V8 adds:

| Index | Serves |
|---|---|
| `(status, deleted_at, published_at)` | every public search's filter **and** the "newest first" order |
| `(country, city)` | "in Germany" and "in Berlin, Germany" (an index serves any prefix of its columns) |
| `(salary_max_per_year)` | the salary filter and sort |

No index on `work_mode`, `employment_type` or `experience_level`: with 3–5 values each, an index would still point at a
large share of the table, and MySQL would rather read the table. `company_id` and `category_id` already have one
(MySQL creates an index for every foreign key).

**Check with EXPLAIN** (on the seeded dev data):
```
EXPLAIN SELECT id FROM job_postings WHERE status = 'PUBLISHED' AND deleted_at IS NULL
        AND expiration_date >= CURDATE() ORDER BY published_at DESC, id DESC LIMIT 20;
→ key: idx_job_postings_public   Extra: Using where; Backward index scan

EXPLAIN SELECT ... AND country = 'SI' AND city = 'Ljubljana';
→ key: idx_job_postings_location   rows: 12
```
"Backward index scan" means the rows come out of the index already in newest-first order — no sorting step
("Using filesort" would mean MySQL sorts the rows itself). InnoDB secondary indexes end with the primary key, so
`id DESC` comes for free.

## 7. Sample data: `DevDataSeeder`

An `ApplicationRunner` runs once after startup. Ours creates 10 companies across the EU, 200 jobs (most public, some
drafts, closed, deleted and expired) and 2 job seekers — so the search has something to find and EXPLAIN has something
to measure.
- `@Profile("dev")` **and** `@ConditionalOnBooleanProperty("app.dev-data.enabled")`: `dev` is our *default* profile,
  so tests use it too; the property is `true` in `application-dev.yaml` and `false` in the test settings.
- `new Random(42)`: a fixed seed gives the same "random" data on every fresh database.
- It runs only if the first sample company doesn't exist yet, inside one transaction (all or nothing).
- Passwords are hashed once and reused: BCrypt is slow on purpose.
- Log in as `hr@northwind.example` (company) or `anna@jobseeker.example` (user), password `dev-password`.
  Jobs expire within 60 days of seeding; start over with `docker compose down -v` (deletes the database volume).

## 8. Things to notice

| What happened | Lesson |
|---|---|
| My test expected 45 €/hour to match only the 90,000 €/year job | 45 × 2080 = 93,600 — more than 90,000. The code was right, the test was wrong; 42 €/hour (87,360) separates them. Check test data by hand. |
| I expected `workMode=MOON&size=51&country=CH` to report three errors; it reported one | A conversion error stops the record from being built, so validation hasn't run yet. |
| The N+1 test expected 2 statements (page + count); the fixed code needed 1 | Spring Data skips `COUNT(*)` when the first page isn't full. Measure, don't assume. |
| I expected an `instance` field in the error JSON (again) | Ours has none (see M1). |

---

## Cheat sheet

```bash
B=http://localhost:8080/api/v1
curl "$B/jobs"                                                   # newest first, 20 per page
curl "$B/jobs?q=java&country=DE&sort=SALARY"
curl "$B/jobs?skills=Java&skills=Docker&workMode=REMOTE"
curl "$B/jobs?minSalary=60000&salaryPeriod=YEAR&page=1&size=10"
docker exec -it job-board-backend-mysql-1 mysql -ujobboard -pjobboard jobboard   # then: EXPLAIN SELECT ...
```

**Next — M6 Applications:** users apply to public jobs with their CV (a copy of the reference, so a new CV doesn't
change old applications), withdraw and re-apply, save jobs; companies review applications, which become REVIEWED on
first view, then ACCEPTED or REJECTED.
