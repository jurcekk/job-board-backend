# M1 — Accounts & auth

**Goal of M1:** people can sign up as a job seeker (USER) or as a company (COMPANY), confirm their email through a
link, log in to get a token, reach only their own role's pages, and change or reset their password. Every error comes
back in one standard JSON format.

**What exists after M1** (new or changed files only):

```
src/main/resources/db/migration/
└── V1__create_accounts_and_profiles.sql   accounts, account_tokens, users, companies
src/main/java/com/jobboard/
├── auth/
│   ├── Account, AccountToken, Role, TokenType       JPA entities and enums
│   ├── AccountRepository, AccountTokenRepository    Spring Data repositories
│   ├── AuthController      /auth/register/*, verify-email, resend-verification, login, forgot/reset-password
│   ├── AccountController   PUT /account/password
│   ├── AuthService         the rules: register, verify, login, passwords
│   ├── AccountTokenService creates and checks the single-use email links
│   ├── JwtService          creates the login token (JWT)
│   ├── AuthMailer          sends the emails, after the database commit
│   ├── SecurityConfig      who may call what; JWT checking; 401/403 handling
│   ├── *Request, *Response records (the JSON going in and out), ValidPassword (custom validation rule)
│   └── VerificationEmailRequested, PasswordResetRequested   events
├── user/      User entity, UserRepository, UserService, UserController (GET /users/me), UserProfileResponse
├── company/   Company entity, CompanyRepository, CompanyService, CompanyController (GET /companies/me), ...
└── common/
    ├── AppProperties       our own settings (app.*) as a typed record
    ├── OpenApiConfig       Swagger UI's "Authorize" button
    └── error/              ApiException and its subclasses, GlobalExceptionHandler, FieldErrorDetail
src/test/java/com/jobboard/
├── ApiTestBase.java        shared setup + helpers for all API tests
├── RecordingMailSender.java   a fake mail sender that keeps emails in a list
├── auth/                   Registration, EmailVerification, Login, AccessRules, Password API tests; unit tests
├── user/, company/         repository tests (@DataJpaTest)
```

The endpoints:

| Who | Endpoint | Answer |
|---|---|---|
| Anyone | `POST /api/v1/auth/register/user` `{email, password, firstName, lastName}` | 201 + account |
| Anyone | `POST /api/v1/auth/register/company` `{email, password, name}` | 201 + account |
| Anyone | `POST /api/v1/auth/verify-email` `{token}` | 204 |
| Anyone | `POST /api/v1/auth/resend-verification` `{email}` | always 204 |
| Anyone | `POST /api/v1/auth/login` `{email, password}` | 200 `{accessToken, tokenType, expiresIn}` |
| Anyone | `POST /api/v1/auth/forgot-password` `{email}` | always 204 |
| Anyone | `POST /api/v1/auth/reset-password` `{token, newPassword}` | 204 |
| Logged in | `PUT /api/v1/account/password` `{currentPassword, newPassword}` | 204 |
| USER | `GET /api/v1/users/me` | 200 + profile |
| COMPANY | `GET /api/v1/companies/me` | 200 + profile |

---

## 1. The database: one login table, two profile tables

Both kinds of account log in the same way, so login data lives in **one** table, `accounts` (email, password hash,
role, verified?). What differs, the profile, lives in `users` or `companies`.

- **Shared primary key (1:1).** `users.account_id` is both the primary key *and* a foreign key to `accounts.id`.
  A user row can't exist without its account, and there is no second id to keep in sync.
- **Constraints in the database, not only in Java.** `UNIQUE (email)`, `CHECK (role IN ('USER','COMPANY'))`,
  foreign keys. Java checks first and gives nice messages; the database is the last line of defense when two
  requests race (see the 409 safety net in section 6).
- **`ON DELETE CASCADE` vs no cascade.** Deleting an account deletes its `users` row and tokens automatically. For
  `companies` there is deliberately *no* cascade: companies are only soft-deleted (M7), so the database refuses a
  real delete. `CompanyRepositoryTests` proves it.
- **Flyway** runs `V1__create_accounts_and_profiles.sql` once and records it in `flyway_schema_history`.
  **Never edit a migration that has already run anywhere**: add `V2__...` instead. Hibernate only *validates*
  that the entities match the tables (`ddl-auto: validate`); it never changes the schema itself.

## 2. JPA entities and repositories

An **entity** is a Java class mapped to a table; Hibernate (the JPA implementation) turns objects into SQL.

```java
@Entity
@Table(name = "accounts")
public class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;   // AUTO_INCREMENT
    @Enumerated(EnumType.STRING) private Role role;   // stored as 'USER', not as 0 — safe to reorder the enum
    ...
    protected Account() { }                            // JPA needs it; protected so our code can't misuse it
    public Account(String email, String passwordHash, Role role) { ... }
    @PrePersist void onCreate() { createdAt = updatedAt = Instant.now(); }   // runs right before INSERT
    public void markEmailVerified() { emailVerified = true; }               // no setters: named actions instead
}
```

- **No setters.** Instead of `setEmailVerified(true)` there is `markEmailVerified()`. The class only allows changes
  that make sense, and the code reads like the business rule.
- **Column names** come from field names: `passwordHash` → `password_hash` (Spring Boot's naming strategy).
- **Relations.** `AccountToken` has `@ManyToOne(fetch = LAZY) Account account` (many tokens, one account).
  `User` has `@MapsId @OneToOne(fetch = LAZY) Account account`: `@MapsId` copies the account's id into the user's
  `@Id` when saving. **LAZY** means "load the account only when someone calls `getAccount()`" — saves queries,
  but needs an open transaction at that moment (section 3).
- **Repositories** are interfaces; Spring Data writes the implementation at startup:

  | Method name | SQL Spring Data generates |
  |---|---|
  | `findByEmail(String email)` | `SELECT ... WHERE email = ?` |
  | `existsByEmail(String email)` | `SELECT 1 ... WHERE email = ? LIMIT 1` |
  | `findByTokenHashAndType(hash, type)` | `... WHERE token_hash = ? AND type = ?` |
  | `deleteByAccountAndTypeAndUsedAtIsNull(account, type)` | finds those rows, then deletes each |

  `JpaRepository` adds `save`, `findById`, `findAll`, `count`, `deleteById`, ...
- **`@Lock(PESSIMISTIC_WRITE)`** on `findByTokenHashAndType` adds `FOR UPDATE` to the SELECT: the token row stays
  locked until the transaction ends. If the same reset link is clicked twice at the same moment, the second request
  waits, then sees `used_at` already set. Without the lock both could read "unused" and both succeed — a
  classic **race condition**.

## 3. Transactions

`@Transactional` on a service method means: *everything in here succeeds together, or nothing is saved.*

- `registerUser` inserts an account, a user and a token. If any INSERT fails, all are **rolled back**, so there's
  never an account without a profile.
- **Dirty checking.** `verifyEmail` loads an account and calls `markEmailVerified()` — and never calls `save()`.
  Entities loaded inside a transaction are *managed*: at commit, Hibernate compares them with what it loaded and
  writes an `UPDATE` for whatever changed.
- **`@Transactional(readOnly = true)`** (login, `/me`): only reads, so Hibernate skips the change check.
- **`open-in-view: false`** (set in M0) closes the database session when the service method returns. That's why
  `UserService` builds `UserProfileResponse` *inside* its transaction: `user.getAccount().getEmail()` loads the
  LAZY account, which needs the session. Outside it you'd get a `LazyInitializationException`.
- **How it works:** Spring wraps the service in a **proxy**. A call from outside goes through the proxy, which
  starts the transaction, calls your method, and commits (or rolls back on a `RuntimeException`). A call from
  *inside the same class* skips the proxy — so `@Transactional` on a private helper does nothing.

## 4. Layers: controller → service → repository

| Layer | Knows about | Example |
|---|---|---|
| Controller | HTTP: URLs, status codes, JSON | `AuthController.login` maps `POST /auth/login` to a method |
| Service | the business rules, transactions | `AuthService.login`: right password? verified? → token |
| Repository | the database | `AccountRepository.findByEmail` |

**Records as DTOs.** The JSON going in and out is described by small records (`RegisterUserRequest`,
`AccountResponse`, `LoginResponse`...), never by entities:
- a response record decides exactly which fields leave the server (the password hash can't leak by accident);
- the database can change without changing the API;
- a request record can't set fields it shouldn't (e.g. `emailVerified` or `role`).

**Bean Validation** checks request records before the controller method runs (`@Valid @RequestBody`):
`@NotBlank`, `@Email`, `@Size(max = 254)`, `@NotNull`... and our own `@ValidPassword`:
at least 8 characters and **at most 72 bytes**, because BCrypt only reads the first 72 bytes (letters like `č` take
2 bytes in UTF-8). One annotation, used by registration, change password and reset password.

## 5. Passwords: BCrypt

We never store a password, only `passwordEncoder.encode(password)`, e.g. `$2a$10$N9qo8uLOickgx2ZMRZoMye...`.
- **Salted:** a random salt is mixed in and stored inside the hash, so two people with the same password get
  different hashes, and precomputed tables of common passwords are useless.
- **Deliberately slow** (`$10$` = 2¹⁰ rounds): checking one password takes milliseconds, but trying billions of
  guesses against a stolen database takes far too long.
- **Login** hashes the attempt with the stored salt and compares: `passwordEncoder.matches(raw, hash)`.

## 6. Errors: one format for everything (RFC 9457 Problem Details)

```json
{"title": "Conflict", "status": 409, "detail": "An account with this email already exists."}
```
Validation errors add a list, so a frontend can show each message next to its field:
```json
{"title": "Invalid request", "status": 400, "detail": "One or more fields are invalid.",
 "errors": [{"field": "email", "message": "must be a well-formed email address"}]}
```

`GlobalExceptionHandler` (`@RestControllerAdvice`) catches exceptions from every controller:

| Status | Meaning | Comes from |
|---|---|---|
| 400 | your request is wrong | Bean Validation, broken JSON, `BadRequestException` (expired link, wrong current password) |
| 401 | who are you? | no/invalid/expired token (Spring Security), `UnauthorizedException` (wrong login) |
| 403 | I know you, but no | wrong role (Spring Security), `ForbiddenException` (email not verified) |
| 404 | doesn't exist | `NotFoundException` |
| 409 | clashes with existing data | `ConflictException` (email taken), `DataIntegrityViolationException` (safety net) |

- **One parent class.** `NotFoundException`, `ConflictException`, ... all extend `ApiException`, which carries
  its HTTP status. One `@ExceptionHandler(ApiException.class)` handles them all. Services throw
  `new ConflictException("...")` and never deal with HTTP themselves.
- **The 409 safety net.** Two identical sign-ups at the same moment can both pass `existsByEmail`; the database's
  `UNIQUE` constraint stops the second, and the handler turns that into a 409 instead of a 500.
- **Security errors** happen in filters, before any controller, so the advice wouldn't see them.
  `SecurityConfig` passes them to Spring MVC's exception handling by hand (`handlerExceptionResolver`), so 401 and
  403 use the same format. The 401 also keeps the standard `WWW-Authenticate: Bearer ...` header.

## 7. Email links: verification and password reset

**The token** (`AccountTokenService`):
- 32 bytes from **`SecureRandom`** (unpredictable, unlike `Random`), written as 43 URL-safe characters.
- **Only its SHA-256 hash is stored.** A leaked database or backup doesn't contain usable links.
- **Why SHA-256 and not BCrypt?** BCrypt slows down guessing of human passwords; nobody can guess 256 random bits,
  so there's nothing to slow down. And BCrypt's random salt would make looking the token up impossible; SHA-256
  gives the same hash every time, so `WHERE token_hash = ?` works.
- **Rules:** verification links last 24 hours, reset links 1 hour; each works **once**; asking for a new link
  deletes the old unused one; unknown, expired and used tokens all get the same 400 (no hints for guessers).
- **Types are separate:** a verification token can't reset a password (`WHERE ... AND type = ?`).

**Sending after the commit** (`AuthMailer`):
- The service doesn't send email. It **publishes an event** (`VerificationEmailRequested`) — a small record
  saying "this account needs a link".
- `@TransactionalEventListener` runs the listener **only after the transaction commits**: no email for a sign-up
  that was rolled back, and a slow mail server doesn't hold a database transaction open.
- If sending fails, the account is already saved; we log a warning (with the account id, **not** the email:
  logs shouldn't collect personal data) and the user can ask for a new link.
- In dev, Spring sends real SMTP to **Mailpit** (`localhost:1025`), and you read the mail at `http://localhost:8025`.

**Not revealing who is registered.** `resend-verification` and `forgot-password` always answer 204; login gives
the same 401 for an unknown email and a wrong password. (Honest limits: registration's 409 does reveal a taken
email — most sites accept that — and because emails are sent synchronously, a registered email answers a bit
slower. Async email, planned after the MVP, would fix the timing.)

**Resetting also verifies.** The reset link reached the inbox, which proves the address just like a verification
link, so `resetPassword` also marks the email verified.

## 8. Login and JWT

**What a JWT is:** `header.claims.signature`, each part Base64url-encoded:
```
{"kid":"...","typ":"JWT","alg":"HS256"} . {"sub":"2","role":"USER","iat":1797255690,"exp":1797259290} . <signature>
```
- **Readable by anyone** (encoded, not encrypted) → never put secrets or personal data in it. A test checks the
  claims are exactly `sub`, `iat`, `exp`, `role`.
- **Changeable by no one:** the signature is an HMAC-SHA256 of the first two parts with our secret key. Change one
  character (say, `USER` → `COMPANY`) and the signature no longer matches. `AccessRulesApiTests` does exactly
  that and gets 401.
- **Stateless:** the server stores no sessions; every request carries its proof. Easy to scale, but there's a
  price: **a token can't be cancelled before it expires** — not by logging out, not by changing the password. That's
  why it lives only 1 hour (refresh tokens come after the MVP).

**The secret** (`app.jwt.secret`): HS256 uses one shared key to sign and to check, at least 32 bytes.
The dev secret sits in `application-dev.yaml` — public on GitHub, so dev only. Production sets the environment
variable `APP_JWT_SECRET`; Spring's **relaxed binding** maps it to `app.jwt.secret`.

**Spring Security, request by request** (`SecurityConfig`):
1. `oauth2ResourceServer().jwt()` reads `Authorization: Bearer <token>`, checks signature and expiry with the
   `JwtDecoder` bean.
2. `rolesFromToken()` turns the claim `"role": "USER"` into the authority `ROLE_USER`.
3. The URL rules run **top to bottom; the first match wins**:
   ```java
   .requestMatchers(PUBLIC_PATHS).permitAll()
   .requestMatchers(HttpMethod.POST, "/api/v1/auth/**").permitAll()
   .requestMatchers("/api/v1/users/me/**").hasRole("USER")
   .requestMatchers("/api/v1/companies/me/**").hasRole("COMPANY")
   .anyRequest().authenticated()
   ```
4. **401** if there's no valid token, **403** if the role doesn't match.

Other settings: **CSRF off** (CSRF attacks abuse cookies the browser sends automatically; our token is sent by
code in a header) and **STATELESS** sessions (no `JSESSIONID` cookie).

**"me" is always the caller.** `@AuthenticationPrincipal Jwt jwt` gives the controller the checked token;
`jwt.getSubject()` is the account id. No id in the URL means nobody can ask for someone else's profile.

**Unverified accounts:** login checks the password *first*, then answers 403 "Verify your email...". Only someone
who knows the password learns that the email is unverified.

## 9. Configuration as a typed record

```java
@Validated
@ConfigurationProperties("app")
public record AppProperties(@NotBlank String frontendUrl, @NotBlank String mailFrom, @Valid @NotNull Jwt jwt) {
    public record Jwt(@NotBlank @Size(min = 32) String secret, @NotNull Duration validFor) { }
}
```
- `app.frontend-url` in yaml → `frontendUrl()` in Java (kebab-case to camelCase); `valid-for: 1h` → `Duration`.
- `@ConfigurationPropertiesScan` on the main class finds it; inject it like any bean.
- `@Validated` makes the app **refuse to start** if a setting is missing or too short — fail fast, not at the
  first email or login.

## 10. Tests

61 tests, three kinds:

| Kind | Example | Starts | Speed |
|---|---|---|---|
| Unit test | `AccountTokenTests`, `AccountTokenServiceTests` | nothing, plain Java | milliseconds |
| Repository test | `@DataJpaTest` `UserRepositoryTests` | JPA + MySQL container, each test rolled back | fast |
| API test | `LoginApiTests extends ApiTestBase` | the whole app + MySQL, requests via `MockMvcTester` | slower |

- **`ApiTestBase`** — every API test class extends it, so they share *exactly* the same setup, and Spring's
  **context cache** starts the app once for all of them. API tests aren't rolled back (the app commits, like in
  production), so `@BeforeEach` empties every table. Helpers like `accessTokenOfNewUser("anna@example.com")`
  register, verify and log in an account in one line.
- **A fake instead of a mail server.** `RecordingMailSender` implements Spring's `MailSender` but keeps emails in a
  list. Spring Boot only creates its own sender when the app has none (`@ConditionalOnMissingBean`), so importing
  ours replaces it. Tests read the link out of the email text, like a person clicking it, and can make the "server"
  go down to test failures.
- **Time travel with SQL:** to test an expired link, the test moves `expires_at` back 25 hours instead of waiting.
- **Security tests attack the app:** no token, a made-up token, an expired one, one signed with another secret, a
  real one with the role rewritten — each must get 401.
- **Known test vectors:** `hash("abc")` must equal the official SHA-256 value — proof we hash correctly, not just
  consistently.
- `JobBoardBackendApplicationTests` ("does the app start?") was removed: every API test already starts the app.

## 11. Things that went wrong (and what they teach)

| What happened | Lesson |
|---|---|
| My step 2 explanation showed `"type"` and `"instance"` in error JSON; the real responses don't have them | Check the real output, not your memory of the docs. Both fields are optional in RFC 9457. |
| WARN `inMemoryDatabaseShutdownExecutor ... Failed to determine a suitable driver class` when stopping the app | Harmless DevTools noise: it looks for an in-memory database, but MySQL comes from Docker Compose. |
| Maven says `Process terminated with exit code: 143` | 143 = 128 + 15 (SIGTERM): the app was stopped on purpose, not a crash. |
| The 401 header contains `resource_metadata=".../.well-known/oauth-protected-resource"` | New in Spring Security 7 (RFC 9728): a small JSON document telling clients how to send tokens. |

---

## Cheat sheet

```bash
B=http://localhost:8080/api/v1
curl -X POST $B/auth/register/user -H 'Content-Type: application/json' \
     -d '{"email":"anna@example.com","password":"correct-horse","firstName":"Anna","lastName":"Novak"}'
open http://localhost:8025                                  # copy the token from the email
curl -X POST $B/auth/verify-email -H 'Content-Type: application/json' -d '{"token":"<token>"}'
curl -X POST $B/auth/login -H 'Content-Type: application/json' \
     -d '{"email":"anna@example.com","password":"correct-horse"}'      # copy accessToken
curl $B/users/me -H 'Authorization: Bearer <accessToken>'
```
In Swagger UI: log in, click **Authorize**, paste the `accessToken`.

**Next — M2 Profiles:** seeded reference data (industries, job categories), skills, the full user profile (headline,
bio, phone, location, public/private, work experience, education, skills) and company profile (description,
website, industry, size, location), plus the public reference endpoints. Files (CV, logo) follow in M3.
