# Job Board Backend

[![CI](https://github.com/jurcekk/job-board-backend/actions/workflows/ci.yml/badge.svg)](https://github.com/jurcekk/job-board-backend/actions/workflows/ci.yml)

A REST API for an EU job board. **Job seekers** build a profile, search jobs and apply with their CV. **Companies**
post jobs, review applicants and search an **anonymous** talent pool, where candidates stay hidden until they choose
to apply.

Built step by step to learn backend development with Java and Spring. Every milestone has a lesson in
[`docs/learning/`](docs/learning) that explains the code and the decisions behind it.

## Features

- **Accounts:** register as a job seeker or a company, email verification, login with a JWT, forgot/reset/change
  password, delete the account (a user is erased; a company is hidden, its history kept for applicants)
- **Profiles:** skills, work experience, education, a PDF CV; company profiles with a logo
- **Jobs:** drafts, publishing, closing, soft delete; salary ranges in EUR; expiry within 60 days
- **Search:** public, paginated, every filter combinable (text, country, city, work mode, employment type,
  experience level, category, skills, minimum yearly salary, company), sorted by date or salary
- **Applications:** one per job, withdraw and re-apply, automatic REVIEWED on first open, accept/reject; saved jobs
- **Talent search:** companies find public profiles by skills and place without seeing names, contacts or CVs, and
  invite candidates by email (at most 20 invitations a day)

The full list of decisions is in [`docs/requirements.md`](docs/requirements.md).

## Tech stack

Java 25 · Spring Boot 4.2 (Web MVC, Security with JWT, Data JPA, Validation, Mail) · MySQL 8.4 · Flyway ·
SpringDoc OpenAPI · JUnit 5, AssertJ, Mockito, Testcontainers · Docker Compose (MySQL and Mailpit) · GitHub Actions

## Run it

You need **JDK 25** and **Docker** (running). Then:

```bash
./mvnw spring-boot:run
```

Spring Boot starts MySQL and Mailpit from [`compose.yaml`](compose.yaml), Flyway creates the tables, and the `dev`
profile fills the database with sample data: 10 companies, 200 jobs and 2 job seekers.

| What | Where |
|---|---|
| The API | http://localhost:8080/api/v1 |
| Swagger UI (try every endpoint) | http://localhost:8080/swagger-ui.html |
| Emails the app sends (Mailpit) | http://localhost:8025 |

Sample accounts, all with the password `dev-password`:

| Email | Role |
|---|---|
| `hr@northwind.example` | company (and 9 more: see `DevDataSeeder`) |
| `anna@jobseeker.example` | job seeker, public profile |
| `marko@jobseeker.example` | job seeker, private profile |

## Try the API

- **Swagger UI:** call `POST /api/v1/auth/login`, copy the `accessToken`, press **Authorize** and paste it. Every
  request then sends it.
- **IntelliJ HTTP Client:** the [`http/`](http) folder walks through the whole API in six files (accounts,
  profiles, jobs, applications, talent, account deletion). Choose the `dev` environment and run them in order.
- **curl:**

  ```bash
  TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' \
    -d '{"email":"anna@jobseeker.example","password":"dev-password"}' | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')
  curl -s "localhost:8080/api/v1/jobs?q=java&country=DE&size=5"
  curl -s localhost:8080/api/v1/users/me -H "Authorization: Bearer $TOKEN"
  ```

Errors use one format everywhere ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details):

```json
{"title": "Invalid request", "status": 400, "detail": "One or more fields are invalid.",
 "errors": [{"field": "country", "message": "must be the two-letter code of an EU country, e.g. DE"}]}
```

## Tests

```bash
./mvnw verify
```

The tests start a real MySQL in Docker (Testcontainers). Besides a test class per feature, there are:

- `AcceptanceScenarioTests`: the whole MVP story in one test, from registering a company to deleting accounts
- `EndpointAccessTests`: who may call each endpoint (401/403), compared with the app's real list of endpoints and
  with what the API docs claim

GitHub Actions runs the same build on every push.

## Configuration

`application.yaml` holds what all environments share; `application-dev.yaml` holds the development values, and
`dev` is the default profile. Anywhere else, set the profile and the values as environment variables:

| Variable | Meaning |
|---|---|
| `SPRING_PROFILES_ACTIVE` | e.g. `prod` (anything but `dev` turns off the sample data) |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | the MySQL database |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT` (+ username and password) | the mail server |
| `APP_JWT_SECRET` | signs the login tokens; at least 32 random characters, **secret** |
| `APP_FRONTEND_URL` | where links in emails point, and the only origin CORS allows |
| `APP_STORAGE_ROOT` | the folder for uploaded files |

The JWT secret in `application-dev.yaml` is public and only for development.

## Project layout

Package by feature, under `src/main/java/com/jobboard/`:

| Package | Contents |
|---|---|
| `auth` | accounts, registration, login and JWT, email links, the security rules |
| `user`, `company` | profiles, CV and logo |
| `job` | job postings, their life cycle, the public search |
| `application`, `savedjob` | applications and saved jobs |
| `talent` | the anonymous talent search and invitations |
| `deletion` | deleting an account |
| `file` | storing uploaded files |
| `reference` | categories, industries, skills |
| `common` | shared pieces: error handling, paging, time, OpenAPI |
| `dev` | sample data for the `dev` profile |

The database schema is in `src/main/resources/db/migration/` (Flyway, `V1` … `V11`).

## License

[MIT](LICENSE)
