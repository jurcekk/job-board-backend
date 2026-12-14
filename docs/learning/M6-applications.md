# M6 — Applications and saved jobs

**Goal of M6:** job seekers apply to public jobs with their CV and an optional cover letter, see what happened to
their applications, withdraw and re-apply, and keep a list of saved jobs. Companies review the applications to their
jobs and accept or reject them.

**What exists after M6** (new or changed files only):

```
src/main/resources/db/migration/V9__create_applications_and_saved_jobs.sql
src/main/java/com/jobboard/application/
├── JobApplication.java, ApplicationStatus.java    the entity and its status rules
├── JobApplicationRepository.java                  incl. JPQL "as the company may see it"
├── UserApplicationService + Controller            apply, my applications, withdraw
├── CompanyApplicationService + Controller         list per job, open, decide, CV download
├── ApplicationCvUsage.java                        implements user.CvUsage
└── ApplyRequest, ApplicationStatusRequest, MyApplicationResponse, AppliedJob, ApplicantSummary, ApplicationDetails
src/main/java/com/jobboard/user/CvUsage.java       "is this CV still needed?" (an interface)
src/main/java/com/jobboard/savedjob/               SavedJob (composite key), service, controller
pom.xml                                            Mockito as a declared Java agent
```

| Who | Endpoint | |
|---|---|---|
| USER | `POST /jobs/{id}/applications` | body optional: `{"coverLetter": "..."}` |
| USER | `GET /users/me/applications` | all, newest first; deleted jobs: `"removed": true` |
| USER | `POST /applications/{id}/withdraw` | |
| COMPANY | `GET /jobs/{id}/applications` | own job; withdrawn ones hidden |
| COMPANY | `GET /applications/{id}` | first open → REVIEWED |
| COMPANY | `PATCH /applications/{id}/status` | `{"status": "ACCEPTED" \| "REJECTED"}` |
| both | `GET /applications/{id}/cv` | the CV sent with the application |
| USER | `GET /users/me/saved-jobs`, `PUT`/`DELETE /users/me/saved-jobs/{jobId}` | |

---

## 1. One application per job: check in code, guarantee in the database

```sql
CONSTRAINT uq_job_applications_job_user UNIQUE (job_posting_id, user_id)
```
The service looks for an existing application first and answers 409 "You've already applied to this job." But two
requests arriving at the same moment can both find nothing and both insert. The **unique constraint** lets only one
through; the other gets a `DataIntegrityViolationException`, which `GlobalExceptionHandler` already turns into 409.

Rule of thumb: the code gives the friendly message, the database gives the guarantee.

## 2. Business rules in one place — and unit tests for them

```
APPLIED ──company opens it──▶ REVIEWED ──company decides──▶ ACCEPTED ◀──▶ REJECTED
   └──────── user withdraws ──────┴──▶ WITHDRAWN ──user applies again──▶ APPLIED
```
Every rule is a method on `JobApplication` (`reapply`, `withdraw`, `markReviewed`, `decide`), the same idea as the job
state machine in M4. Because it's plain Java, **`JobApplicationTests` tests it without Spring or a database**:
```java
private final JobApplication application = new JobApplication(null, null, null, "Hello", DAY_1);

@Test
void aDecidedApplicationCantBeWithdrawn() {
    application.decide(ApplicationStatus.REJECTED, DAY_1);
    assertThatThrownBy(() -> application.withdraw(DAY_2)).isInstanceOf(ConflictException.class);
}
```
These run in milliseconds. The job, user and CV are `null` because these rules don't look at them.

Some details:
- `markReviewed` changes something only the first time (`reviewedAt` keeps the first moment).
- `decide` also counts as reviewing: a company can accept without opening the application first.
- Re-applying reuses the row (the unique constraint allows only one) and resets it: new CV, new cover letter, new
  `appliedAt`, `reviewedAt = null` — for the company it's a fresh application.

## 3. Mockito: testing a service alone

`UserApplicationServiceTests` replaces the repositories with **mocks** — stand-ins that return what the test tells
them to and remember how they were called:
```java
@ExtendWith(MockitoExtension.class)
class UserApplicationServiceTests {
    @Mock private JobApplicationRepository applications;
    ...
    @Test
    void withoutACvNothingIsSaved() {
        when(user.getCv()).thenReturn(null);                       // arrange
        assertThatThrownBy(() -> service.apply(USER_ID, JOB_ID, null))
                .isInstanceOf(ConflictException.class);             // act + assert
        verify(applications, never()).save(any());                  // and nothing was saved
    }
}
```
- `when(...).thenReturn(...)` sets up an answer; `verify(...)` checks a call happened (or `never()` did).
- `ArgumentCaptor` grabs the object passed to `save(...)` so the test can look inside it.
- `Clock.fixed(...)`: with an injected Clock (M4), "now" is whatever the test says.
- `MockitoExtension` is strict: a `when(...)` the test never uses fails the test. That keeps tests honest.

Mocks check *decisions*; the API tests check that everything works *together*. Both are useful.

(Mockito needs a Java agent to mock classes. It used to attach itself while running, which newer JDKs warn about,
so `pom.xml` now passes it to the test JVM with `-javaagent:...` as Mockito's documentation describes.)

## 4. The CV an application was sent with

`job_applications.cv_file_id` copies the **reference** (not the file). A new CV changes `users.cv_file_id`; existing
applications keep pointing at the old file, so the company keeps seeing what it received. That means:
- **Replacing or deleting the CV must not delete a file an application uses.** `UserCvService.deleteIfUnused(old)`
  asks first. Such a file is deleted together with the account later (M7).
- **Re-applying with a newer CV** can leave the old file used by nothing — `apply` offers it for deletion too.
- The database backs this up: `cv_file_id` has a foreign key **without** `ON DELETE`, so a used file's row can't be
  deleted at all.

## 5. Dependency inversion: `CvUsage`

The question "is this CV used by an application?" belongs to the `user` package (the CV code asks it), but only the
`application` package can answer it. And `application` already depends on `user` (an application has a user).
If `UserCvService` called `JobApplicationRepository` directly, each package would depend on the other — a cycle, where
nothing can be understood or changed alone.

```java
package com.jobboard.user;
public interface CvUsage { boolean isInUse(StoredFile cv); }          // what the user package needs

package com.jobboard.application;
@Component class ApplicationCvUsage implements CvUsage { ... }        // provided from outside
```
Spring finds the one bean implementing `CvUsage` and injects it into `UserCvService`. The dependency now points one
way only: `application → user`. This is the "D" of the SOLID principles: **depend on abstractions** (an interface you
own), **not on details** (someone else's repository).

## 6. Who sees which application

- **The applicant:** their own (`findByIdAndUserAccountId`), withdrawn ones included, and a deleted job shows
  `"removed": true` with only the company left (the frontend writes "Job removed").
- **The company:** one JPQL query states all the conditions — its own job, the job not deleted, the application not
  withdrawn:
  ```java
  where a.id = :id and a.job.company.accountId = :companyId
    and a.job.deletedAt is null and a.status <> ...WITHDRAWN
  ```
  `a.job.company.accountId` walks through the associations; Hibernate writes the JOINs.
- **The CV download** is for both sides. Account ids are unique across users and companies, so the service tries "the
  caller's own application" and then "an application to the caller's job".
- Applications are **not anonymous**: the company sees name, email, phone and CV. (Talent search, in M7, is.)

## 7. A GET that changes something

`GET /applications/{id}` marks the application REVIEWED. GETs are supposed to be **safe** (no changes). This one is
a deliberate exception from the plan, and it is still **idempotent**: calling it ten times has the same effect as once,
because only the first call changes anything.

## 8. HTTP methods, chosen on purpose

| | Why |
|---|---|
| `POST /jobs/{id}/applications` | creates something new (201) |
| `PATCH /applications/{id}/status` | changes *one part* of a resource (`PUT` would replace all of it) |
| `PUT /users/me/saved-jobs/{jobId}` | "this job is on my list": repeating it changes nothing (idempotent) |
| `DELETE /users/me/saved-jobs/{jobId}` | removing a job that isn't there is fine too: 204 |

## 9. A composite key: saved jobs

`saved_jobs` has no id column: `(user_id, job_posting_id)` *is* the key. In JPA:
```java
@Embeddable
public record SavedJobId(@Column(name = "user_id") Long userId,
                         @Column(name = "job_posting_id") Long jobPostingId) implements Serializable { }

@EmbeddedId private SavedJobId id;
@ManyToOne(fetch = LAZY) @JoinColumn(name = "job_posting_id", insertable = false, updatable = false)
private JobPosting job;           // read-only: the key already writes job_posting_id
```
Why not `@ManyToMany` like a user's skills? Because this link has a column of its own (`saved_at`). As soon as a link
carries data, it becomes an entity.

## 10. Things to notice

| What happened | Lesson |
|---|---|
| A test's setup updated the profile without checking the answer; the request was missing `profilePublic`, failed with 400, and the test failed later, far from the cause | Assert the status of setup requests too: fail where the problem is. |
| My manual check got 405 from PATCH | My script called `/applications/1` instead of `/applications/1/status`. 405 means "this path exists, but not with this method" — check the URL first. |

---

## Cheat sheet

```bash
B=http://localhost:8080/api/v1; J='Content-Type: application/json'
U='Authorization: Bearer <anna token>'; C='Authorization: Bearer <northwind token>'   # password dev-password
curl -X PUT -H "$U" -F "file=@cv.pdf" $B/users/me/cv
curl -X POST -H "$U" -H "$J" -d '{"coverLetter":"Hello!"}' $B/jobs/<jobId>/applications
curl -H "$U" $B/users/me/applications
curl -H "$C" $B/jobs/<jobId>/applications
curl -H "$C" $B/applications/<id>                                    # → REVIEWED
curl -X PATCH -H "$C" -H "$J" -d '{"status":"ACCEPTED"}' $B/applications/<id>/status
curl -H "$C" -OJ $B/applications/<id>/cv
curl -X PUT -H "$U" $B/users/me/saved-jobs/<jobId> ; curl -H "$U" $B/users/me/saved-jobs
```

**Next — M7 Talent search and account deletion:** companies search public profiles anonymously and invite candidates
(at most 20 invitations a day → 429); users and companies can delete their accounts.
