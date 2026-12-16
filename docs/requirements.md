# Job Board Backend: Requirements

A REST API for a job board. **Job seekers** search and apply for jobs; **companies** post jobs, review applicants
and search for anonymous candidates. The MVP is backend-only; the web app followed in a separate repository, job-board-frontend.

Built with Java 25, Spring Boot 4, Maven and MySQL, in small steps, as a hands-on way to learn backend development.

## Decisions

| Area | Decision |
|---|---|
| Stack | Java 25, Spring Boot 4.x, Maven wrapper; package-by-feature: `com.jobboard.{auth,user,company,job,application,talent,common}` |
| Database | MySQL 8.4 in Docker Compose; Flyway SQL migrations (`ddl-auto=validate`); plain Java and records, no Lombok |
| Accounts | Shared `accounts` login table (role USER or COMPANY) with `users` / `companies` profiles (1:1); no admin in the MVP; the email can't be changed in the MVP |
| Auth | JWT bearer token valid for 1 hour in the MVP; since 1.0, a 15-minute JWT and a 30-day refresh token in httpOnly cookies. The email must be verified before login; unverified accounts are kept and can request a new link. Password reset by email, change password, delete account |
| Company sign-up | Email, password and name only; country and description are required before publishing the first job |
| Job posting | Title, description, work mode (ON_SITE / HYBRID / REMOTE), employment type, experience level, category, skills, required salary range in **EUR** (min–max and period), city and country, expiration date (from tomorrow up to 60 days ahead, extendable) |
| Job lifecycle | DRAFT → PUBLISHED → CLOSED; edit, close early, **soft delete** (applicants see "Job removed"); an expired job is hidden and can't be applied to |
| Browse and search | Public (no login); all filters can be combined; paginated; sort by newest or by salary |
| Reference lists | About 15 categories and 15 industries, seeded by Flyway; skills are free text, created on first use, case-insensitive |
| Applications | A PDF CV is **required**, the cover letter is optional. Status: APPLIED → REVIEWED → ACCEPTED / REJECTED. Withdrawing and saved jobs are included. The company can switch between ACCEPTED and REJECTED, a user can re-apply after withdrawing, and an application becomes REVIEWED automatically when the company first opens it |
| Applicants | Applications are **not** anonymous: the company sees the applicant's name, contact details and CV |
| Talent search | **Anonymous**: headline, bio, skills, experience, education, city and country. Name, email, phone and CV are hidden. A company can invite a candidate to apply to one of its jobs; the platform emails the candidate. The candidate's identity is revealed only if they apply |
| Invitations | The candidate applies (identity revealed) or declines (the company sees "Declined", still anonymous). No second invitation for the same job; at most 20 invitations per company per day |
| Profiles | User: headline, bio, skills, city and country, phone, work experience, education, CV, public on/off. Company: description, website, logo, industry, size, city and country |
| Company size | 1–10, 11–50, 51–200, 201–500, 501–1000, 1000+ |
| Market | EU-wide: `country` is an ISO 3166 alpha-2 code, limited to the 27 EU member states; "today" for expiry is calculated in `Europe/Brussels` time; texts and emails in English |
| Job description | Markdown stored as plain text (max ~20,000 characters); the frontend renders it |
| Files | Stored in a local folder behind a `StorageService` interface (S3 later) |
| Account deletion | **Company: soft delete.** The email is replaced with a placeholder (so the address can register again), the password is cleared, `deleted_at` is set and the logo file is deleted. The company and its jobs are hidden; applicants see "Job removed" with the company name. **User: hard delete.** Profile, applications, invitations, saved jobs and CV files are erased (right to be forgotten) |
| API | JSON REST API under `/api/v1` with CORS for the future frontend; Swagger UI for trying it out |
| Tests | JUnit and Mockito unit tests; API tests against a real MySQL via Testcontainers |
| Git | Public GitHub repository; GitHub Actions runs `./mvnw verify` on every push |
| License | MIT |

### Defaults
- IDs are `BIGINT` auto-increment.
- Passwords need at least 8 characters.
- Keyword search uses SQL `LIKE` in the MVP; a search engine comes later.
- Emails are sent synchronously in the MVP.

## Technical conventions
- **Config:** `application.yaml` holds shared settings; `application-dev.yaml` holds local development settings
  (Mailpit, a dev JWT secret, the `./uploads` folder, CORS origins `http://localhost:5173` and `:3000`).
  Production secrets come from environment variables and are never committed.
- **JPA:** `open-in-view=false`, LAZY relations, `Instant` timestamps in UTC, `LocalDate` expiration dates,
  `BigDecimal` for money, enums stored as strings.
- **Security:** stateless JWT with Spring Security's built-in support (HS256, 1 hour). The token carries the
  account id (`sub`) and the role. Passwords are hashed with BCrypt; CSRF is off because tokens travel in a header.
  Role rules live in `SecurityConfig`; ownership checks live in the services.
- **Errors:** one `@RestControllerAdvice` returns RFC 9457 `ProblemDetail` responses: 400 (validation, with field
  errors), 401, 403, 404, 409 and 429.
- **DTOs:** Java records with Bean Validation annotations, mapped by hand with `from(entity)` methods. Pages are
  returned as a `PageResponse<T>` record. Talent search has its own anonymous DTO, so hidden fields can't leak.

## Data model

```
accounts          id, email UNIQUE, password_hash, role (USER|COMPANY), email_verified, deleted_at NULL,
                  created_at, updated_at
account_tokens    id, account_id, type (EMAIL_VERIFICATION|PASSWORD_RESET), token_hash UNIQUE, expires_at, used_at
users             account_id PK/FK, public_id (random UUID for talent search), first_name, last_name,
                  headline, bio, phone, city, country, profile_public, cv_file_id
work_experiences  id, user_id, job_title, company_name, start_date, end_date NULL, description
educations        id, user_id, school, degree, field_of_study, start_date, end_date NULL
companies         account_id PK/FK, name, description, website_url, industry_id,
                  company_size (S_1_10|S_11_50|S_51_200|S_201_500|S_501_1000|S_1000_PLUS),
                  city, country (EU ISO code), logo_file_id, deleted_at NULL
stored_files      id, owner_account_id, storage_key UNIQUE, original_filename, content_type, size_bytes, created_at
industries, categories   id, name UNIQUE   (seeded by Flyway)
skills            id, name UNIQUE          (created on first use, case-insensitive)
user_skills       user_id + skill_id
job_postings      id, company_id, title, description, work_mode, employment_type, experience_level,
                  category_id, salary_min, salary_max, salary_currency (EUR), salary_period (HOUR|MONTH|YEAR),
                  city, country, status (DRAFT|PUBLISHED|CLOSED), expiration_date, published_at,
                  deleted_at NULL (soft delete), created_at, updated_at
job_posting_skills  job_posting_id + skill_id
job_applications  id, job_posting_id, user_id, cv_file_id, cover_letter,
                  status (APPLIED|REVIEWED|ACCEPTED|REJECTED|WITHDRAWN), applied_at, reviewed_at, updated_at,
                  UNIQUE(job_posting_id, user_id)
saved_jobs        user_id + job_posting_id, saved_at
talent_invitations  id, job_posting_id, user_id, message, status (PENDING|APPLIED|DECLINED),
                  created_at, responded_at, UNIQUE(job_posting_id, user_id)
```

User data hangs off `users` with `ON DELETE CASCADE`, so deleting a user erases everything that belongs to them.
Companies and jobs are only soft-deleted (`deleted_at`), so applicants' history stays intact. The main
search-filter columns are indexed.

## REST API (`/api/v1`)

| Who | Endpoints |
|---|---|
| Anyone | `POST /auth/register/user`, `/auth/register/company`, `/auth/verify-email`, `/auth/resend-verification`, `/auth/login`, `/auth/forgot-password`, `/auth/reset-password` |
| Anyone | `GET /jobs` (filters `q, country, city, workMode, employmentType, experienceLevel, categoryId, skills, minSalary + period, companyId`, plus `page, size, sort`), `GET /jobs/{id}`, `GET /companies/{id}`, `/companies/{id}/jobs`, `/companies/{id}/logo`, `/categories`, `/industries`, `/skills?q=` |
| Logged in | `PUT /account/password`, `DELETE /account` (confirm with password) |
| USER | `GET/PUT /users/me`, `PUT /users/me/skills`, CRUD `/users/me/experiences` and `/users/me/educations`, `PUT/GET/DELETE /users/me/cv`, `POST /jobs/{id}/applications`, `GET /users/me/applications`, `POST /applications/{id}/withdraw`, `GET /users/me/saved-jobs`, `PUT/DELETE /users/me/saved-jobs/{jobId}`, `GET /users/me/invitations`, `POST /users/me/invitations/{id}/decline` |
| COMPANY | `GET/PUT /companies/me`, `PUT /companies/me/logo`, `GET /companies/me/jobs`, `POST /jobs`, `PUT /jobs/{id}`, `POST /jobs/{id}/publish`, `/jobs/{id}/close`, `DELETE /jobs/{id}`, `GET /jobs/{id}/applications`, `GET /applications/{id}`, `PATCH /applications/{id}/status`, `GET /applications/{id}/cv`, `GET /talent`, `GET /talent/{publicId}`, `POST /talent/{publicId}/invitations` |

## Business rules

- **Email links.** Login fails until the email is verified, and a new link can be requested at any time. The
  verification link is valid for 24 hours and the reset link for 1 hour; both are single-use and stored hashed.
  `forgot-password` gives the same response whether or not the email exists.
- **Job visibility.** A job is public only while it is `PUBLISHED`, not deleted, and `expiration_date >= today`.
  Drafts, closed jobs and expired jobs are visible only to their company.
- **Publishing.** The company profile must have a country and a description. The expiration date must be between
  tomorrow and 60 days ahead (extending it follows the same rule). The salary must satisfy
  `salary_min <= salary_max` and is in EUR. Publishing also reopens a closed job.
- **Job location.** Country is always required and must be one of the 27 EU member states (ISO code). City is
  required for on-site and hybrid jobs and optional for remote ones. "Today" for expiry is calculated in
  `Europe/Brussels` time.
- **Deleting a job.** `DELETE /jobs/{id}` sets `deleted_at`. The job disappears everywhere for everyone, but its
  applications stay, and applicants see it as "Job removed".
- **Applying.** Only USER accounts can apply. The job must be public and the user must have uploaded a CV. Each
  user has one application per job (a second attempt returns 409). The application keeps its own reference to the
  CV, so uploading a new CV doesn't change past applications.
- **Application status.**
  - The user can withdraw while the application is APPLIED or REVIEWED. A withdrawn application can be submitted
    again: the same row goes back to APPLIED.
  - When the company first opens an application, it becomes REVIEWED automatically.
  - The company sets ACCEPTED or REJECTED and can switch between the two. WITHDRAWN can only be changed by the user
    re-applying.
- **Ownership.** Companies can only access their own jobs and applications. An applicant's CV is visible to the
  applicant and to the companies they applied to.
- **Talent search.**
  - It covers only users with `profile_public`. Results and profiles are anonymous and addressed by a random
    `public_id`; name, email, phone and CV are never included.
  - A company can invite a candidate to one of its public jobs, once per job and candidate, and at most 20 times
    per day (the 21st invitation returns 429). The platform emails the candidate the company name, the job link and
    a message, and the invitation shows up in the candidate's `/users/me/invitations`.
  - Applying to that job marks the invitation APPLIED, and the company learns who the candidate is. Declining marks
    it DECLINED; the company sees "Declined", the candidate stays anonymous, and they can't be invited to that job
    again.
- **Uploads.** A CV must be a PDF of at most 5 MB; a logo must be PNG, JPEG or WebP of at most 2 MB. Files are
  stored under random UUID names, never the client's filename.
- **Account deletion.** Deleting an account requires the password.
  - **User:** hard delete. The profile, applications, invitations, saved jobs and tokens are erased via cascade,
    and the CV files are removed after the transaction commits.
  - **Company:** soft delete. The email is replaced with a placeholder (so the address can register again), the
    password hash is cleared, `deleted_at` is set on the account, the company and all its jobs, and the logo file
    is removed. Applicants keep their applications and see "Job removed" with the company name.

## Milestones

| # | What gets built |
|---|---|
| M0 Setup | Project, Docker Compose (MySQL, Mailpit), config profiles, Swagger UI, first Testcontainers test, license, this document, GitHub repository with CI |
| M1 Accounts & auth | Accounts, users and companies tables; registration; email verification via Mailpit; login with JWT; `SecurityConfig` role rules; change, forgot and reset password; error handling and validation |
| M2 Profiles | Industries, categories, skills, profile fields, work experience, education; profile and reference-data endpoints |
| M3 Files | `StorageService`; CV upload and download; company logo upload and public download |
| M4 Job postings | Draft, edit, publish, close, soft delete; publishing rules; ownership checks; company job list; public job and company pages |
| M5 Job search | Every filter combined (JPA Specifications), paging and sorting, indexes, sample data for development |
| M6 Applications | Apply, my applications, withdraw and re-apply, automatic REVIEWED, accept/reject, CV access, saved jobs |
| M7 Talent & deletion | Anonymous talent search, invitations (email, decline, daily limit), deleting accounts |
| M8 Polish | Tests for every 401/403 case, CORS, OpenAPI docs with the Authorize button, README, end-to-end scenario test, `.http` request files |

## After the MVP
1. **Notifications and async:** emails on new applications and status changes, job alerts (saved searches and a
   scheduled digest), `@Async` and `@TransactionalEventListener`, then a message broker (RabbitMQ or Kafka).
2. **Caching with Redis:** measure a baseline on a large dataset first, then cache job, company and reference
   reads, with invalidation on writes.
3. **Search engine:** Elasticsearch or OpenSearch for job and talent search (relevance ranking, typo tolerance),
   kept in sync with the database, compared with the MySQL version.
4. **Deployment:** container image, production profile with secrets from environment variables, managed MySQL,
   a cloud host, and a GitHub Actions deploy step. Done in 1.0: the image, the `prod` profile and a one-server
   Docker Compose setup (the frontend's `docs/deploy.md`); still open: managed MySQL and a deploy step.

Smaller follow-ups: changing email, more currencies, an admin role, rate limiting beyond logins, metrics.
Refresh tokens, a limit on wrong passwords and a health check came in 1.0.

## MVP acceptance scenario
1. A company registers, verifies its email via Mailpit, and logs in. Publishing fails until its country and
   description are filled in. It adds a logo, creates a draft job with skills, and publishes it. An expiration date
   more than 60 days ahead is rejected.
2. An anonymous search finds the job with each filter. Drafts, closed, expired and deleted jobs never appear.
3. A user registers and verifies. Applying without a CV fails. The user fills in their profile, makes it public,
   uploads a CV, saves the job and applies. Applying a second time returns 409.
4. The company opens the application and it becomes REVIEWED. The company sets ACCEPTED, then switches to
   REJECTED, and the user sees each change.
5. The user withdraws a different application and then re-applies to that job.
6. The company soft-deletes a job; its applicants see "Job removed".
7. Talent search finds the public user by skill, and the response contains no name, email, phone or CV. A private
   user stays hidden. The company invites the public user: the email arrives in Mailpit and the invitation shows in
   `/users/me/invitations`. Inviting the same user to the same job again returns 409. A second user declines an
   invitation and the company sees "Declined" without a name. A 21st invitation on the same day returns 429.
8. Forgot password, reset password and change password work; an unverified account can't log in but can resend
   its link.
9. A USER can't create jobs (403), a company can't edit another company's job, and a request without a token gets
   401.
10. Deleting a user account erases its data and CV files. Deleting a company account hides the company and its
    jobs, lets its email register again, and its applicants still see "Job removed".
11. A non-EU country code or a non-EUR salary is rejected with 400.
