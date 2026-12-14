# M8 — Polish: access rules, CORS, API docs, the whole story

**Goal of M8:** nothing new for job seekers or companies. Instead, the API becomes easier to trust (every access
rule tested, the whole story tested end to end), easier to use (API docs with an Authorize button, request files,
a README) and ready for a browser frontend (CORS).

**What exists after M8** (new or changed files only):

```
README.md                                             what it is, how to run, try and configure it
http/1-accounts.http … 6-delete-account.http          the whole API, for IntelliJ's HTTP Client
http/http-client.env.json, sample-cv.pdf, sample-logo.png
src/main/java/com/jobboard/common/OpenApiConfig.java  API info + the bearer-token scheme (Authorize button)
src/main/java/com/jobboard/auth/SecurityConfig.java   + CORS for the frontend's origin
src/test/java/com/jobboard/auth/EndpointAccessTests.java   who may call what, for all 57 endpoints
src/test/java/com/jobboard/auth/CorsTests.java
src/test/java/com/jobboard/AcceptanceScenarioTests.java    the MVP acceptance scenario, as one test
```

---

## 1. A table that can't fall behind

The security rules live in `SecurityConfig`, as a list of path patterns. The danger isn't a wrong rule. It's a
**missing** one: someone adds `GET /api/v1/companies/me/stats`, forgets to think about who may call it, and the last
rule (`anyRequest().authenticated()`) lets every logged-in account in, job seekers included.

`EndpointAccessTests` writes the intended access down once, as data:

```java
new Endpoint(HttpMethod.GET, "/api/v1/talent", COMPANY),
new Endpoint(HttpMethod.POST, "/api/v1/jobs/{jobId}/applications", USER),
...
```

and then checks it from three sides:

| Test | Catches |
|---|---|
| `theTableListsEveryEndpointOfTheApplication` | An endpoint nobody decided about. Spring MVC knows every `@GetMapping`, `@PostMapping`, ... (the `RequestMappingHandlerMapping` bean); the test compares that list with the table. A new endpoint fails the build until it's added to the table, with a decision. |
| `withoutATokenOnlyPublicEndpointsLetYouIn` | A protected endpoint that answers without a token. |
| `eachRoleIsRefusedTheOtherRolesEndpoints` | A company reaching a user's endpoint, or the other way round. |

The requests send no body and made-up ids. That's fine: Spring Security answers 401 or 403 **before** any
controller runs, so these requests never change data. For the endpoints that *should* let the caller in, the answer
is then 400 or 404, and "not 401 or 403" is all the test needs to know.

**Soft assertions.** A normal `assertThat` stops the test at the first failure. With 57 endpoints you want to see
all the broken ones at once:

```java
SoftAssertions softly = new SoftAssertions();
for (Endpoint endpoint : ENDPOINTS) {
    softly.assertThat(send(endpoint, null)).as(endpoint.key()).isEqualTo(401);
}
softly.assertAll();   // fails here, listing every failure, each labelled by .as(...)
```

A **table-driven test** (the cases as data, one loop of checks) is worth it whenever many cases follow the same
rule. Adding a case is one line, and the table doubles as documentation.

---

## 2. CORS: what it is and what it isn't

Your frontend will run at `http://localhost:5173` and call the API at `http://localhost:8080`. Different port means
different **origin** (scheme + host + port), and a browser doesn't let a page read answers from another origin
unless that server allows it. This is the **same-origin policy**: it keeps a random website you visit from reading
your bank's API with your cookies.

**CORS** (Cross-Origin Resource Sharing) is how a server says "this origin may read my answers". For a request with a
token or a JSON body, the browser first asks with an `OPTIONS` request, the **preflight**:

```
OPTIONS /api/v1/jobs
Origin: http://localhost:5173
Access-Control-Request-Method: POST
Access-Control-Request-Headers: authorization, content-type
```

and only sends the real request if the answer allows it:

```
Access-Control-Allow-Origin: http://localhost:5173
Access-Control-Allow-Methods: GET,POST,PUT,PATCH,DELETE
Access-Control-Allow-Headers: authorization, content-type
Access-Control-Max-Age: 3600            ← remember this for an hour
```

The configuration is a bean (`SecurityConfig.corsConfigurationSource`) plus `.cors(Customizer.withDefaults())` in the
filter chain. Spring Security then answers preflights itself, before the login check (a preflight never carries a
token).

What CORS is **not**: a security wall for the API. curl, Postman or another server ignore it completely. It protects
people *using a browser*, and the API itself is still protected by its tokens. Two details:

- `setExposedHeaders(Content-Disposition)`: JavaScript may only read a few response headers by default. The CV
  download's filename is in `Content-Disposition`, so the frontend needs it exposed.
- No `allowCredentials`: that's for cookies. Our token travels in the `Authorization` header, which the frontend
  adds itself.

The allowed origin is `app.frontend-url`, the same setting the email links use, so production needs one value
changed, not two.

---

## 3. API docs that match the code

SpringDoc reads the controllers and records and produces an **OpenAPI** description (`/v3/api-docs`, JSON) and
Swagger UI (`/swagger-ui.html`) from it. It can't guess two things, so `OpenApiConfig` adds them:

1. **Info:** title, version, a description with the sample accounts, the license.
2. **How to log in:** a security scheme "HTTP bearer, format JWT", required by every endpoint. That's what makes
   Swagger UI show the **Authorize** button and send the token with every request.

Public endpoints cancel the requirement with an empty annotation, so the docs show a lock only where a token is
needed:

```java
@SecurityRequirements // public: no token needed (see OpenApiConfig)
@RestController
public class PublicJobController { ... }
```

Documentation that lies is worse than none. So the access table checks the docs too: `theApiDocsShowWhichEndpointsNeedAToken`
reads `/v3/api-docs` and requires `"security": []` (public) on exactly the endpoints the table calls PUBLIC.
If someone opens an endpoint in `SecurityConfig` but forgets the annotation, or the other way round, a test fails.

---

## 4. The whole story in one test

Every feature has its own test class, with every rule tested separately. `AcceptanceScenarioTests` checks something
different: that the features **work together**. It follows the plan's acceptance scenario through the HTTP API: a
company joins and publishes, visitors search, a job seeker applies, the company decides, invitations, passwords,
access rules, and finally both accounts are deleted.

Each step needs the state of the steps before it (the same company, jobs and people), and `ApiTestBase` empties the
tables before every test. So it's **one** test method, which calls one private method per step:

```java
@Test
void theWholeStory() {
    aCompanyJoinsAndPublishesAJob();          // 1
    anonymousVisitorsFindOnlyPublicJobs();    // 2
    ...
}
```

When it fails, the stack trace names the step method, and the line says which check.

**A test that passes on the first run proves less than it seems.** Maybe it checks nothing. So once, on purpose,
I broke a rule (the daily invitation limit set to 21) and ran it again. It failed where it should:
`expected: 429 but was: 201 at theCompanyFindsAndInvitesTalent`. Then the rule went back. This is a tiny, manual
version of **mutation testing**: tools like PIT do this automatically, changing the code in hundreds of small ways
and reporting each change no test noticed.

**One shortcut through the database:** "expired jobs never appear" needs a job whose expiration date has passed.
The API only accepts future dates, so the test sets the date with SQL. A test may take a shortcut where real time
would be needed, as long as it's visible and commented.

---

## 5. Request files

`http/*.http` are plain-text HTTP requests that IntelliJ runs with ▶. They complement Swagger UI: they're saved in
the repository, show a whole flow in order, and pass values from one answer to the next request:

```
POST {{baseUrl}}/auth/login
Content-Type: application/json

{"email": "hr@northwind.example", "password": "dev-password"}

> {% client.global.set("companyToken", response.body.accessToken); %}
```

`{{baseUrl}}` comes from `http-client.env.json` (choose "dev" at the top); the `> {% ... %}` script runs on the
answer and saves the token for later requests (`Authorization: Bearer {{companyToken}}`). The verification and
reset links are read from Mailpit's own API (`GET {{mailpit}}/message/latest`), the way a person would click them.

---

## 6. What "production-ready" means (and what's still missing)

"Done" for a backend means more than "the endpoints work". A checklist, and where this project stands:

| | |
|---|---|
| ✅ Every rule has a test; the whole story has a test; CI runs them on every push | |
| ✅ One error format everywhere; validation on every input | |
| ✅ Secrets come from the environment; the dev secret is clearly dev-only | |
| ✅ Database changes are versioned migrations; Hibernate only validates | |
| ✅ The API is documented, and the docs are tested against the rules | |
| ⏳ Refresh tokens (logins last an hour) | After the MVP |
| ⏳ Rate limiting beyond invitations (login attempts!) | After the MVP |
| ⏳ Monitoring: health checks, metrics, structured logs (Spring Boot Actuator) | After the MVP |
| ⏳ Swagger UI turned off or protected in production (`springdoc.swagger-ui.enabled=false`) | With the deployment |
| ⏳ Files in object storage (S3) instead of a local folder, for more than one server | `StorageService` is ready for it |

---

## 7. Things to notice

| What happened | Lesson |
|---|---|
| My first CORS test used an AssertJ method that doesn't exist in this Spring version (`headers().hasValueSatisfying`) | When an API doesn't have the method you expect, a plain `getResponse().getHeader(...)` with an ordinary `assertThat` always works. |
| I wrote the README's error example from memory: both the `title` and the country message were wrong | Copy examples from the code or a real response, never from memory. A README with wrong examples costs readers more than no example. |

---

## Cheat sheet

```bash
./mvnw spring-boot:run                     # app + MySQL + Mailpit, with sample data
open http://localhost:8080/swagger-ui.html # log in, Authorize, try everything
open http://localhost:8025                 # Mailpit: the emails
./mvnw verify                              # all tests, like CI
./mvnw test -Dtest=AcceptanceScenarioTests # just the whole story
```

**That's the MVP.** The plan's "After the MVP" list has the next big topics: notifications and `@Async`, caching
with Redis, a search engine, and deployment.
