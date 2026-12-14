# M4 — Job postings

**Goal of M4:** companies create jobs as drafts, edit them, publish them (with rules), close and reopen them, and
delete them. Anyone can read published jobs and company pages.

**What exists after M4** (new or changed files only):

```
src/main/resources/db/migration/V7__create_job_postings.sql   job_postings, job_posting_skills
src/main/java/com/jobboard/common/
├── MarketTime.java      the Clock bean: "today" in Brussels, ticking in microseconds
└── DbTime.java          now() cut to the precision MySQL keeps
src/main/java/com/jobboard/job/
├── JobPosting.java                  the entity + its state machine (publish / close / delete)
├── JobStatus, WorkMode, EmploymentType, ExperienceLevel, SalaryPeriod   enums
├── Salary.java                      @Embeddable record: min, max, currency, period
├── JobPostingRequest, SalaryRequest, ValidJobPosting, JobPostingValidator   input + cross-field rules
├── JobPostingResponse, JobSummary   a whole job / one row of a list
├── CompanyJobService + Controller   POST /jobs, PUT /jobs/{id}, /publish, /close, DELETE, GET /companies/me/jobs
└── PublicJobService + Controller    GET /jobs/{id}, GET /companies/{id}/jobs
src/main/java/com/jobboard/company/
├── CompanySummary.java              id, name, logoUrl (shown next to each job)
└── CompanyPageController, CompanyPageResponse   GET /companies/{id} (public, no email)
```

---

## 1. Enums: a fixed list of values

```java
public enum WorkMode { ON_SITE, HYBRID, REMOTE }

@Enumerated(EnumType.STRING)   // stored as 'HYBRID', not as 1
private WorkMode workMode;
```
- An **enum** is a type with a fixed set of values. The compiler rejects `WorkMode.MOON`, and JSON `"workMode": "MOON"`
  is refused by Jackson before our code runs (400).
- Always `EnumType.STRING`. The default, `ORDINAL`, stores the position (0, 1, 2), so inserting a new value in the
  middle silently changes the meaning of every existing row.
- The database has a `CHECK (work_mode IN ('ON_SITE', 'HYBRID', 'REMOTE'))` too. Adding a value later means a migration
  — a good moment to think about what the new value means.

## 2. A state machine

```
  DRAFT ──publish──▶ PUBLISHED ──close──▶ CLOSED
                         ▲                  │
                         └─────publish──────┘   (reopen)
```
The only way to change `status` is through the entity's methods, and each one checks that the move is allowed:
```java
public void close(Instant now) {
    if (status != JobStatus.PUBLISHED) {
        throw new ConflictException("Only a published job can be closed.");
    }
    status = JobStatus.CLOSED;
    updatedAt = now;
}
```
- There is no `setStatus(...)`, so no code anywhere can skip a rule. This is **encapsulation**: the object guards its
  own rules.
- A forbidden move is **409 Conflict**: the request is well-formed, but it doesn't fit the resource's current state.
- Rules that need *other* data (the company's profile, today's date) live in the service, which checks them before
  calling `job.publish(...)`.
- "Expired" is **not** a state: a PUBLISHED job whose expiration date has passed simply isn't shown. Nothing has to
  run at midnight to "expire" jobs; the query asks `expiration_date >= today`.

## 3. Soft delete

`DELETE /jobs/{id}` doesn't delete the row; it sets `deleted_at`. M6 applications will point to jobs, and applicants
must still see "Job removed" instead of their application vanishing.

The price: **every query must remember** `deletedAt is null`. Ours do:
`findByIdAndCompanyAccountIdAndDeletedAtIsNull`, `findPublic`, `findPublicByCompany`. (Hibernate can add such a
filter automatically with `@SQLRestriction("deleted_at is null")`, but then the row can't be loaded even when you
*want* it — for an application's "Job removed" page, for instance. Here, being explicit is easier to follow.)

## 4. A value object: `@Embeddable record Salary`

```java
@Embeddable
public record Salary(@Column(name = "salary_min") BigDecimal min, @Column(name = "salary_max") BigDecimal max,
                     @Column(name = "salary_currency") String currency,
                     @Enumerated(EnumType.STRING) @Column(name = "salary_period") SalaryPeriod period) { }

@Embedded private Salary salary;   // in JobPosting
```
- A salary has no identity of its own: two "3,000–4,500 EUR per month" are the same thing. That's a **value object**,
  and a record is the perfect Java type for one (immutable, equals by value).
- `@Embeddable` stores its fields as columns of the **owner's** table (`salary_min`, ...). No extra table, no join.
- **Money is `BigDecimal`, never `double`**: `0.1 + 0.2` is `0.30000000000000004` as a double. In the database it's
  `DECIMAL(10,2)`. We call `setScale(2)` before saving so that the response right after a save shows `3000.00`,
  the same as any later read.
- Compare BigDecimals with `compareTo`, not `equals`: `new BigDecimal("3000").equals(new BigDecimal("3000.00"))`
  is **false** (different scale).

## 5. Rules that need two fields

```java
@ValidJobPosting                  // class-level: the validator sees the whole request
public record JobPostingRequest(..., @NotNull @Valid SalaryRequest salary, String city, ...) { }
```
`JobPostingValidator` checks "city is required unless REMOTE" and "max ≥ min", and reports each error **on the field to
fix**, so the frontend can highlight the right input:
```java
context.buildConstraintViolationWithTemplate("must not be lower than the minimum")
        .addPropertyNode("salary").addPropertyNode("max")      // → "field": "salary.max"
        .addConstraintViolation();
```
`@Valid` on the `salary` field makes validation go *into* the nested object (`salary.currency` must be `EUR`).
The database has the same two rules as `CHECK` constraints — the API gives friendly errors, the database guarantees.

## 6. "Today" is a decision: inject a `Clock`

```java
@Bean Clock marketClock() { return Clock.tick(Clock.system(ZoneId.of("Europe/Brussels")), DbTime.PRECISION); }

LocalDate today = LocalDate.now(clock);    // in the service, never LocalDate.now()
```
- `LocalDate.now()` uses the **server's** time zone. Our market is the EU, so the plan fixes it: Brussels time. At
  00:30 in Brussels (winter, UTC+1) it's still yesterday in UTC — on a UTC server without the Clock, a job would stay
  visible for an hour after its last day.
- `Instant` (a moment, for `createdAt`) vs `LocalDate` (a calendar day, for `expirationDate`): a moment is the same
  everywhere; "which day" depends on where you are.
- One injected Clock = one place to decide, and a test could replace it with `Clock.fixed(...)`.
- The expiration date must be between tomorrow and 60 days ahead. It's checked when creating, when it **changes**
  on edit (fixing a typo in an expiring job doesn't force a new date), and again on **publish** (a draft may have
  waited weeks).

## 7. Who sees what

| Job is | Anyone / users / other companies | Its own company |
|---|---|---|
| PUBLISHED, not expired | ✅ `GET /jobs/{id}` | ✅ |
| DRAFT, CLOSED, expired | 404 | ✅ (preview at the same URL) |
| deleted | 404 | 404 |

- **Visibility is a query**, written in JPQL (entity and field names, not tables and columns):
  ```java
  @Query("""
          select j from JobPosting j
          where j.id = :id and j.status = com.jobboard.job.JobStatus.PUBLISHED
            and j.deletedAt is null and j.expirationDate >= :today
          """)
  Optional<JobPosting> findPublic(@Param("id") Long id, @Param("today") LocalDate today);
  ```
- **Optional login:** `GET /jobs/{id}` is `permitAll()`, but if a token is sent it's still checked. Valid → the
  `Jwt` parameter is filled and the company sees its drafts; missing → `jwt` is `null`; broken → 401.
- **Ownership:** a company asking for another company's job gets 404, the same as for a job that doesn't exist, so
  nobody can probe for other companies' drafts.
- **Security rule order:** `/companies/me/**` (COMPANY only) comes before `GET /companies/*` (public). `*` is exactly
  one path segment, so `GET /jobs/*` will *not* open up M6's `/jobs/{id}/applications`.
- **Spring MVC:** `GET /companies/me` and `GET /companies/{id}` both fit `/companies/me`; Spring picks the fixed path.

## 8. Tests

- `jobFields()` in `ApiTestBase` returns a valid job as a `Map`; a test changes one field and sends it:
  `job.put("city", null); postJsonWithToken(JOBS, token, toJson(job))`. Each test shows only what it's about.
- **Time passing** is simulated with SQL: `UPDATE job_postings SET expiration_date = <yesterday>`. Simple and honest:
  the API itself refuses such dates.
- Edges are tested on both sides: tomorrow ✅ / today ❌, +60 days ✅ / +61 ❌, expires today → still shown.

## 9. Things to notice

| What happened | Lesson |
|---|---|
| **CI failed, my Mac passed**: `expected "…13.658186169Z" but was "…13.658186Z"` | On Linux, `Instant.now()` has nanoseconds; `DATETIME(6)` keeps microseconds; macOS clocks only have microseconds. The response right after saving showed the in-memory value, later reads the stored one. Fix: never keep more precision than the database (`DbTime.now()`, the microsecond Clock). This is why CI runs on a different OS than your laptop. |
| I first added `GET /{id}` to `CompanyController`, which is mapped to `/companies/me` | It would have become `/companies/me/{id}`. Check the class-level `@RequestMapping` before adding a method. |
| My first migration comment claimed TEXT is too small for 20,000 characters | `@Size` counts Java `char`s; 20,000 of them are at most 60,000 bytes in UTF-8 — TEXT (65,535) would fit. The test with `"€".repeat(20_000)` checks the real limit. |

---

## Cheat sheet

```bash
B=http://localhost:8080/api/v1; T='Authorization: Bearer <companyToken>'; J='Content-Type: application/json'
curl -X PUT -H "$T" -H "$J" -d '{"name":"Acme","description":"We build rockets.","country":"DE"}' $B/companies/me
curl -H "$T" -H "$J" -d '{"title":"Java Developer","description":"# Hi","workMode":"REMOTE",
  "employmentType":"FULL_TIME","experienceLevel":"MID","categoryId":1,"skills":["Java"],
  "salary":{"min":3000,"max":4500,"currency":"EUR","period":"MONTH"},"country":"DE",
  "expirationDate":"2027-01-31"}' $B/jobs                    # → DRAFT
curl -X POST -H "$T" $B/jobs/<id>/publish                   # → PUBLISHED
curl $B/jobs/<id>                                           # public, no token
curl $B/companies/<companyId>  ;  curl $B/companies/<companyId>/jobs
curl -X POST -H "$T" $B/jobs/<id>/close ; curl -X DELETE -H "$T" $B/jobs/<id>
```

**Next — M5 Search:** `GET /jobs` with combinable filters (text, country, city, work mode, salary, skills, ...),
paging and sorting, built with JPA Specifications; indexes for the filter columns; sample data for development.
