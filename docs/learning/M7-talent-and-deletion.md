# M7 — Talent search, invitations and account deletion

**Goal of M7:** companies search the public profiles of job seekers without learning who they are, and invite a
candidate to apply to one of their jobs. The candidate applies (and only then is revealed) or declines. Every account
can be deleted: a user is erased completely, a company is closed but its history stays for its applicants.

**What exists after M7** (new or changed files only):

```
src/main/resources/db/migration/V10__create_talent_invitations.sql
src/main/resources/db/migration/V11__add_account_deletion.sql
src/main/java/com/jobboard/talent/
├── TalentController, TalentService, TalentSpecs     GET /talent, GET /talent/{publicId}
├── TalentSearchRequest, TalentSummary, TalentProfile  anonymous records: no name, email, phone or CV
├── TalentInvitation, InvitationStatus, TalentInvitationRepository
├── InvitationService, InvitationController         invite (409 twice, 429 after 20 a day), list, decline
├── InvitationSent + InvitationMailer               email after commit
└── InviteRequest, SentInvitationResponse, MyInvitationResponse
src/main/java/com/jobboard/deletion/                 DELETE /account: AccountDeletionService + Controller
src/main/java/com/jobboard/common/Like.java          escaped LIKE patterns (moved out of JobSpecs)
src/main/java/com/jobboard/reference/SkillSpecs.java hasSkill, shared by the job and talent searches
src/main/java/com/jobboard/job/JobReference.java     "a job as a job seeker sees it" (was AppliedJob)
src/main/java/com/jobboard/application/ApplicationSubmitted.java   event: someone applied
src/main/java/com/jobboard/auth/SecurityConfig.java  the token check now asks: does the account still exist?
```

| Who | Endpoint | |
|---|---|---|
| COMPANY | `GET /talent?q=&skills=&country=&city=&page=&size=` | public profiles only, newest members first |
| COMPANY | `GET /talent/{publicId}` | headline, bio, skills, experience, education |
| COMPANY | `POST /talent/{publicId}/invitations` | `{"jobId": 12, "message": "..."}` → 201, 404, 409, 429 |
| COMPANY | `GET /companies/me/invitations` | status per candidate; `applicationId` once they applied |
| USER | `GET /users/me/invitations`, `POST /users/me/invitations/{id}/decline` | |
| anyone logged in | `DELETE /account` | body `{"password": "..."}` → 204 |

---

## 1. Privacy by design: a record without the fields

The talent search returns `TalentSummary(publicId, headline, city, country, skills)`. It doesn't "hide" the name; it
has nowhere to put one. Compare two ways to keep the name out of a response:

| Approach | What goes wrong later |
|---|---|
| Return the `User` entity and mark `firstName` with `@JsonIgnore` | Someone adds `phone` to `User` next year; it appears in the talent search, and nobody notices. |
| Return a record that lists what *may* be shown | A new field in `User` stays out until someone adds it to the record, on purpose. |

The second is an allow-list, the first a deny-list. For private data, always allow-list. The test checks the raw
response text, not just the JSON fields we expect:

```java
assertThat(body(result)).doesNotContain("Anna", "Novak", "anna@example.com", "+386", "cv");
```

A field check (`$.firstName` doesn't exist) would miss the name hidden in some other field; a text check catches it
anywhere.

**The public id.** Profiles are addressed by `users.public_id`, a random UUID, never by the account id. Account ids
are small numbers that count up (1, 2, 3...), so they leak information: how many users there are, who registered
before whom, and the same number appears in other places (applications, logs). A random id links to nothing.

---

## 2. Reusing search code: a generic `Specification<T>`

The job search (M5) already had "has all these skills" and "contains this text". The talent search needs both,
for users. Copying them would mean fixing every future bug twice, so they moved to shared classes:

```java
public static <T> Specification<T> hasSkill(String skillName) { ... }   // reference/SkillSpecs.java
```

`<T>` makes the method **generic**: it works for any entity type, and the caller decides which one.
`SkillSpecs.<JobPosting>hasSkill("Java")` and `SkillSpecs.<User>hasSkill("Java")` are the same code; Java usually
figures out `T` by itself from where the result goes (`List<Specification<User>> specs; specs.add(hasSkill(...))`).
It only needs both entities to have a collection called `skills`. That's checked when the query runs, not when
the code compiles, so both searches have tests that use it.

---

## 3. N+1 for a collection: `@BatchSize`

Each search result lists the person's skills. That is a **collection** (many skills per user), and in M5 we fixed
N+1 with `@EntityGraph`, which joins. For a collection and a page that doesn't work well: the join returns one row
per user *and skill*, so "the first 20 users" can't be cut with `LIMIT 20` in SQL any more. Hibernate then loads
everything and pages in memory, with a warning.

`@BatchSize(size = 50)` on `User.skills` solves it differently. The page of users is loaded as usual, and the first
time one user's skills are needed, Hibernate loads the skills of up to 50 users in that page at once:

```sql
SELECT ... FROM user_skills JOIN skills ... WHERE user_id IN (?, ?, ?, ?, ?, ?)
```

So a page costs 2 queries, however many users it shows (3, with the token check from section 8). The test
`skillsOfAWholePageLoadInOneQuery` counts them.

---

## 4. Invitations: three rules and where each one lives

| Rule | Where | Why there |
|---|---|---|
| Once per job and candidate, even after declining | `UNIQUE (job_posting_id, user_id)` + a check in the service | The check gives a clear 409; the constraint holds even if two requests race. |
| Only to the company's own public job, only public profiles | The service's queries | "Not found among your public jobs" — like M4, ownership is part of the query. |
| At most 20 a day per company → **429 Too Many Requests** | The service, with a lock | See below. |

**429** means "you're allowed to do this, just not this often; try later". It's different from 403 (never allowed)
and 409 (conflicts with the current state).

**"A day"** is a calendar day in Brussels, like the job expiration dates: the count starts at local midnight.

**The race.** The service counts today's invitations, and if there are fewer than 20, adds one. Two requests at the
same moment could both count 19 and both add one: 21. The fix is to make them take turns:

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("select c from Company c where c.accountId = :id")
Optional<Company> findByIdForUpdate(@Param("id") Long id);
```

This runs `SELECT ... FOR UPDATE`. The company's row stays locked until the transaction ends, so the second request
waits at this line until the first has committed, and then counts 20. We lock the company, not the invitations,
because the thing being counted ("this company's invitations today") has no single row of its own.

---

## 5. Two kinds of event listeners

When someone applies to a job they were invited to, the invitation becomes APPLIED. The `application` package
mustn't know about `talent` (talent already uses applications; the other direction would make a cycle), so applying
just announces what happened:

```java
events.publishEvent(new ApplicationSubmitted(jobId, userId, now));
```

Two different listeners appear in M7, and the difference matters:

| | `@EventListener` | `@TransactionalEventListener` |
|---|---|---|
| Runs | immediately, inside `publishEvent` | after the transaction commits |
| Example | `InvitationService.onApplicationSubmitted`: invitation → APPLIED | `InvitationMailer`: send the email |
| If it fails | the whole transaction rolls back: no application either | the data is already saved; we log it |
| Use for | changes that must be saved **together** with the event | things outside the database: email, files |

The email must not go out if saving fails, so it waits for the commit. The status change must not be saved
*without* the application, so it runs inside the same transaction.

**What the company sees.** A declined invitation stays a `publicId` and a status: the company learns nothing about
who said no. Once the candidate applies, `applicationId` appears; following it shows the application with the name,
because the candidate chose to apply.

---

## 6. Deleting a user: a hard delete

"Delete my account" for a person means everything goes (the GDPR's right to erasure). Almost all of it happens in
one statement:

```java
accounts.delete(account);   // DELETE FROM accounts WHERE id = ?
```

Every table with user data has `FOREIGN KEY ... ON DELETE CASCADE` towards `users` or `accounts`, so MySQL deletes the
profile, experience, education, skills, saved jobs, invitations and login links by itself. Two things are done
by hand first, in `AccountDeletionService.eraseUser`:

1. **Applications.** `job_applications.cv_file_id` has no `ON DELETE` (M6: a CV must stay while an application
   uses it), and the CV rows would also be deleted by the cascade (their owner is the account). Whether MySQL
   deletes the applications or the files first isn't promised. If the files come first, the delete fails. So we
   delete the applications ourselves, with one JPQL statement:

   ```java
   @Modifying
   @Query("delete from JobApplication a where a.user.accountId = :userId")
   void deleteAllOfUser(@Param("userId") Long userId);
   ```

   `@Modifying` tells Spring this query changes rows instead of returning them.

2. **Files.** A rollback brings back database rows, but not bytes deleted from disk. `FileService.delete` deletes
   the row now and the bytes only after the commit (the M3 pattern).

---

## 7. Deleting a company: a soft delete

A company's jobs have applicants, and those applicants should still see "you applied to *Acme*; the job was removed".
Deleting the company row would take that away (and it's refused anyway: `fk_companies_account` has no cascade, on
purpose). So the company is **closed** instead:

| What | Why |
|---|---|
| `deleted_at` on account, company and all its jobs | Hidden everywhere: page and job list 404, jobs gone from search |
| Email → `deleted-{id}` | Frees the real address so it can register again (`email` is UNIQUE). The placeholder has no `@`: registration and the reset form both require a valid address, so nobody can register `deleted-7` or ask for a reset link to it. |
| Password hash → `NULL` | With no hash, no password can match. That's why V11 makes the column nullable. Login also skips deleted accounts explicitly, because the login form doesn't check the email's format. |
| Unused login links deleted | An old reset link could otherwise set a new password on the closed account. |
| Logo file deleted | Nobody can see it any more, and the company asked to leave. |

---

## 8. A token outlives its account

A JWT is checked with the secret key alone. That's what makes it fast, and also what makes it impossible to
cancel. Until M7, a deleted company's token kept working for up to an hour: it could have posted new jobs for a
company that no longer exists.

Common fixes:

| Fix | Cost |
|---|---|
| Very short tokens (5 minutes) plus refresh tokens | More moving parts; planned for after the MVP. |
| A list of cancelled tokens, checked on every request | The list has to be stored and shared between servers. |
| **Check the account on every request** | One lookup by primary key per request. |

We took the last one; it's the simplest that's correct. Spring lets us add our own check to the decoder:

```java
OAuth2TokenValidator<Jwt> accountStillActive = jwt ->
        accounts.existsByIdAndDeletedAtIsNull(Long.valueOf(jwt.getSubject()))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "The account has been deleted.", null));
decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), accountStillActive));
```

`setJwtValidator` *replaces* the default checks, so we chain both: `createDefault()` (expiry) and ours. A refused
token gives 401, like any other bad token.

Two older tests changed with it. `AccessRulesApiTests` used to expect 404 for the token of a deleted account (the
request reached the controller, which didn't find the account); now it's refused at the door with 401. The talent
query-count test went from 2 to 3 statements. When a test changes because the behaviour changed on purpose, say so
in the test. A test that changes for no clear reason hides a bug.

---

## 9. A package on top

`AccountDeletionService` needs accounts, companies, jobs, applications and files. Putting it in `auth` would make
`auth` depend on everything, and everything already depends on `auth` (for `Account`): a cycle. It lives in its own
package, `deletion`, which depends on all the others while nothing depends on it. When one piece of code needs
many packages, a new package on top is often the cleanest place for it.

---

## 10. Things to notice

| What happened | Lesson |
|---|---|
| My first test helper built the profile JSON with `toJson(...)` and then patched the phone in with `String.replace` | If test code needs a trick, write it plainly (a `HashMap` with `put` calls). Tests are read more often than they're written. |
| The build log shows `Cannot delete or update a parent row: ... fk_companies_account` | Expected: `CompanyRepositoryTests` checks that MySQL refuses to hard-delete a company. Not every WARN line is a problem, but read each one once. |

---

## Cheat sheet

```bash
B=http://localhost:8080/api/v1; J='Content-Type: application/json'
C='Authorization: Bearer <northwind token>'; U='Authorization: Bearer <anna token>'   # password dev-password
curl -H "$C" "$B/talent?skills=Java&country=SI"
curl -H "$C" $B/talent/<publicId>
curl -X POST -H "$C" -H "$J" -d '{"jobId": 2, "message": "Hi!"}' $B/talent/<publicId>/invitations
curl -H "$C" $B/companies/me/invitations
curl -H "$U" $B/users/me/invitations
curl -X POST -H "$U" $B/users/me/invitations/<id>/decline
curl -X DELETE -H "$U" -H "$J" -d '{"password": "dev-password"}' $B/account     # careful: really deletes
```

The invitation email lands in Mailpit: http://localhost:8025

**Next — M8 Polish:** 401/403 tests for every endpoint group, CORS for the frontend, OpenAPI docs, a README, an
end-to-end test of the whole story, and `.http` files to try every endpoint from the IDE.
