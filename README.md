# Job Board · backend

[![CI](https://github.com/jurcekk/job-board-backend/actions/workflows/ci.yml/badge.svg)](https://github.com/jurcekk/job-board-backend/actions/workflows/ci.yml)

A REST API for a job board in the European Union. **Job seekers** build a profile, search jobs and apply with their
CV. **Companies** post jobs, review applicants and search an **anonymous** talent pool: candidates stay hidden until
they choose to apply.

Built step by step to learn Java and Spring. Every milestone has a lesson in [`docs/learning/`](docs/learning) that
explains the code and the decisions behind it.

The web app for it lives in [job-board-frontend](https://github.com/jurcekk/job-board-frontend):

![The job search in the frontend](docs/screenshots/frontend.png)

## Features

- **Accounts:** sign up as a job seeker or a company, email confirmation, forgotten and changed passwords,
  deleting the account
- **Logins:** a short JWT (15 minutes) and a refresh token (30 days, renewed with use, changed every time) in
  httpOnly cookies with CSRF protection for the web app, or the JWT as a Bearer token for API tools; logins end on
  logout, password changes and reuse of an old refresh token; too many wrong passwords mean a pause
- **Profiles:** skills, work experience, education, a PDF CV; company profiles with a logo
- **Jobs:** drafts, publishing, closing; salary ranges in EUR; jobs expire within 60 days; applicant counts for
  the company; a list of the companies that are hiring
- **Search:** public and paginated, every filter combinable (text, country, city, work mode, employment type,
  experience, category, skills, minimum salary, company), sorted by date or salary
- **Applications:** one per job, withdraw and apply again, marked as seen when the company opens it, accept or
  reject; saved jobs
- **Talent search:** companies find public profiles by skills and place without seeing names, contacts or CVs, and
  invite people by email (20 invitations a day)

All the decisions are in [`docs/requirements.md`](docs/requirements.md).

## Tech stack

Java 25 · Spring Boot 4.2 (Web MVC, Security with JWT, Data JPA, Validation, Mail) · MySQL 8.4 · Flyway ·
SpringDoc OpenAPI · JUnit 5, Mockito, Testcontainers · Docker Compose · GitHub Actions

## Run it

You need **JDK 25** and **Docker** (running).

```bash
./mvnw spring-boot:run
```

Spring Boot starts MySQL and Mailpit from [`compose.yaml`](compose.yaml), Flyway creates the tables, and sample data
is added: 10 companies, 200 jobs and 2 job seekers.

| What | Where |
|---|---|
| The API | http://localhost:8080/api/v1 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Emails the app sends (Mailpit) | http://localhost:8025 |

Sample accounts, password `dev-password`:

| Email | Account |
|---|---|
| `hr@northwind.example` | company |
| `anna@jobseeker.example` | job seeker, public profile |
| `marko@jobseeker.example` | job seeker, private profile |

## Try the API

Open **Swagger UI**, call `POST /api/v1/auth/login`, copy the `accessToken`, press **Authorize** and paste it.

![Swagger UI](docs/screenshots/swagger-ui.png)

Or use the [`http/`](http) folder in IntelliJ (choose the `dev` environment), or curl:

```bash
curl -s "localhost:8080/api/v1/jobs?q=java&country=DE&size=5"
```

Errors always come in one format ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details):

```json
{"title": "Invalid request", "status": 400, "detail": "One or more fields are invalid.",
 "errors": [{"field": "country", "message": "must be the two-letter code of an EU country, e.g. DE"}]}
```

## Tests

```bash
./mvnw verify
```

The tests run against a real MySQL in Docker (Testcontainers). `AcceptanceScenarioTests` plays the whole story from
signing up to deleting accounts, and `EndpointAccessTests` checks who may call each of the endpoints. GitHub Actions
runs the build on every push.

## Configuration

Development values are in `application-dev.yaml` (`dev` is the default profile). Anywhere else, set them as
environment variables:

| Variable | Meaning |
|---|---|
| `SPRING_PROFILES_ACTIVE` | e.g. `prod` (anything but `dev` turns off the sample data) |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | the MySQL database |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | the mail server; the `prod` profile logs in with STARTTLS on port 587 |
| `APP_JWT_SECRET` | signs the login tokens; at least 32 random characters, **keep it secret** |
| `APP_FRONTEND_URL` | the frontend's address: links in emails point there, and CORS allows only it |
| `APP_STORAGE_ROOT` | the folder for uploaded CVs and logos |
| `APP_MAIL_FROM` | the sender of the emails, e.g. `Job Board <no-reply@jobs.example.com>` |
| `APP_JWT_VALID_FOR`, `APP_SESSION_VALID_FOR` | how long an access token (15m) and an unused login (30d) last |
| `APP_SESSION_SECURE_COOKIES` | login cookies over HTTPS only; `true` except in the `dev` profile |

## Project layout

Package by feature, under `src/main/java/com/jobboard/`:

| Package | Contents |
|---|---|
| `auth` | accounts, sign-up, login and JWT, email links, security rules |
| `user`, `company` | profiles, CV and logo |
| `job` | job postings and the public search |
| `application`, `savedjob` | applications and saved jobs |
| `talent` | the anonymous talent search and invitations |
| `deletion` | deleting an account |
| `file`, `reference`, `common`, `dev` | uploads; categories and skills; shared pieces; sample data |

The database schema is in `src/main/resources/db/migration/` (Flyway).

## Production

`SPRING_PROFILES_ACTIVE=prod` (set in the `Dockerfile`): no sample data, no Swagger UI, `/actuator/health` only,
login cookies over HTTPS only, and the client's address taken from the reverse proxy's `X-Forwarded-For`.

```bash
docker build -t job-board-backend .
```

The frontend repository has the [deploy guide](https://github.com/jurcekk/job-board-frontend/blob/main/docs/deploy.md):
the whole site on one server with Docker Compose, MySQL and automatic HTTPS, with backups and updates.

## License

[MIT](LICENSE)
