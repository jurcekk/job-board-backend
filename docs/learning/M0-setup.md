# M0 — Project setup

**Goal of M0:** an empty but complete project. It builds with one command, starts its own database and email
inbox, has tests running against a real MySQL, and runs those tests on GitHub after every push.
No job board features yet — those start in M1.

**What exists after M0:**

```
job-board-backend/
├── pom.xml                         Maven build file: Java version, libraries, plugins
├── mvnw, mvnw.cmd, .mvn/           Maven wrapper: downloads the right Maven version for you
├── compose.yaml                    Docker containers for development: MySQL + Mailpit
├── src/main/java/com/jobboard/
│   ├── JobBoardBackendApplication.java   the main class: starts everything
│   └── auth/SecurityConfig.java          which URLs are public
├── src/main/resources/
│   ├── application.yaml            settings shared by all environments
│   ├── application-dev.yaml        settings for your machine only
│   └── db/migration/               Flyway SQL migrations (empty until M1)
├── src/test/java/com/jobboard/
│   ├── JobBoardBackendApplicationTests.java    "does the app start?"
│   ├── TestcontainersConfiguration.java        starts a throwaway MySQL for tests
│   ├── TestJobBoardBackendApplication.java     run the app with a Testcontainers MySQL
│   └── auth/SecurityConfigTests.java           public vs protected URLs
├── .github/workflows/ci.yml        GitHub Actions: build + test on every push
├── docs/requirements.md            what we're building and the rules
├── docs/learning/                  these lesson files
└── LICENSE                         MIT
```

---

## 1. Java and Maven basics

### JDK, JVM, Java 25
- The **JDK** (Java Development Kit) contains the compiler (`javac`) and the **JVM** (Java Virtual Machine) that runs
  compiled code. Java source (`.java`) is compiled to bytecode (`.class`), which the JVM runs on any OS.
- **Java 25** is an LTS (long-term support) release: supported for years, which is what libraries and companies
  target. Your Mac also has JDK 27 (newer, not LTS); both can be installed side by side.
- **`JAVA_HOME`** tells tools which JDK to use. `~/.zshrc` now contains
  `export JAVA_HOME=$(/usr/libexec/java_home -v 25)`, so every new terminal uses Java 25.
  IntelliJ ignores `JAVA_HOME` and uses the project SDK (File → Project Structure → SDK).

### Maven: the build tool
Maven compiles the code, downloads libraries, runs tests and packages the app. Everything is described in `pom.xml`
("Project Object Model"):

- **Coordinates** — every Maven project and library has a unique `groupId:artifactId:version`.
  Ours is `com.jobboard:job-board-backend:0.0.1-SNAPSHOT` (`SNAPSHOT` = still in development).
- **Parent** — `spring-boot-starter-parent` gives us sensible defaults and, most importantly, a list of library
  versions that are tested together. That's why most `<dependency>` entries have **no `<version>`**: the parent
  decides. SpringDoc is not managed by Spring, so it needs its own `<version>3.2.1</version>`.
- **Dependencies and scopes** — a scope says *when* a library is on the classpath:

  | Scope | Available when | Example |
  |---|---|---|
  | (none) = compile | always | `spring-boot-starter-webmvc` |
  | `runtime` | when the app runs, not when compiling | `mysql-connector-j` (we only talk to it through JDBC interfaces) |
  | `test` | only in `src/test` | Testcontainers, `*-test` starters |
  | `optional` | not passed on; left out of the final jar | DevTools, Docker Compose support (dev only) |

- **Starters** — a starter is a "bundle" dependency: `spring-boot-starter-data-jpa` pulls in Hibernate, Spring
  Data, a connection pool, etc. Spring Boot 4 split itself into smaller modules, so each starter now has a matching
  `-test` starter with the test helpers for that feature.
- **Libraries are downloaded once** into `~/.m2/repository` and shared by all your Maven projects.
- **Build output goes to `target/`** (git-ignored; delete it any time with `./mvnw clean`).

### The Maven wrapper
`./mvnw` is a small script that downloads exactly the Maven version written in
`.mvn/wrapper/maven-wrapper.properties` (3.10.2) and runs it. Nobody has to install Maven, and you, IntelliJ and
GitHub Actions all use the same version.

### Lifecycle: the commands you'll use
Maven runs *phases* in order; asking for a later phase runs all earlier ones:
`validate → compile → test → package → verify`.

| Command | What it does |
|---|---|
| `./mvnw compile` | compile `src/main` |
| `./mvnw test` | compile + run tests |
| `./mvnw verify` | compile + test + build the jar + final checks — **the "is everything OK?" command**, also used by CI |
| `./mvnw spring-boot:run` | start the app (dev profile, Docker Compose included) |
| `./mvnw clean` | delete `target/` |
| `./mvnw -Dtest=SecurityConfigTests test` | run one test class |

---

## 2. Spring Boot: how the app starts

```java
@SpringBootApplication
public class JobBoardBackendApplication {
    public static void main(String[] args) {
        SpringApplication.run(JobBoardBackendApplication.class, args);
    }
}
```

`@SpringBootApplication` is three annotations in one:
1. **`@Configuration`** — this class may define beans (see section 3).
2. **`@EnableAutoConfiguration`** — look at the libraries on the classpath and the settings, and configure things
   automatically. MySQL driver + JPA on the classpath → a database connection pool and Hibernate are created for you.
   Spring Security on the classpath → every URL is locked.
3. **`@ComponentScan`** — find our own classes (controllers, services, …) in **this package and all its
   sub-packages**. That's why the main class sits in the root package `com.jobboard` and every feature lives below
   it: `com.jobboard.auth`, `com.jobboard.job`, … (*package-by-feature*: one package per feature instead of one per
   layer, so everything about jobs is in one place).

**Auto-configuration backs off when you define your own.** Spring Security's default is "lock everything and show a
login form". As soon as we defined our own `SecurityFilterChain` bean in `SecurityConfig`, the default stepped aside.
This pattern — sensible default, replaceable by declaring your own bean — is everywhere in Spring Boot.

**DevTools** restarts the app automatically when compiled classes change (e.g. after IntelliJ builds, or after
`./mvnw compile`). That's why a running app picked up the new `SecurityConfig` without a manual restart.

---

## 3. Beans and dependency injection

A **bean** is an object that Spring creates, configures and keeps for you (usually one instance per app). All beans
live in the **application context** — think of it as a big map from types to ready-made objects.

Two ways to create beans:
- **Annotate a class**: `@Component`, or its more specific versions `@Service`, `@Repository`, `@RestController`,
  `@Configuration`. Component scanning finds and creates them.
- **A `@Bean` method inside a `@Configuration` class** — used when you need to build the object yourself, or it's a
  library class you can't annotate. Example from this milestone:

  ```java
  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception { ... }
  ```
  Spring calls this method once at startup. Notice the parameter: Spring *gives* us an `HttpSecurity` — that's
  dependency injection.

**Dependency injection (DI):** a class says what it needs (usually as constructor parameters) and Spring passes it
in, instead of the class creating it with `new`. Preview of M1:

```java
@Service
public class AuthService {
    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;

    // Spring sees the constructor and passes the matching beans in.
    public AuthService(AccountRepository accounts, PasswordEncoder passwordEncoder) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
    }
}
```

Why bother?
- **Testing:** in a unit test you pass a fake (mock) repository into the constructor — no database needed.
- **Swapping implementations:** code depends on an interface (`StorageService` in M3); which implementation is used
  (local folder now, S3 later) is decided by configuration, not by the code that uses it.
- **One shared instance** of expensive things (connection pool, mail sender) instead of many.

We use **constructor injection** in application code (fields can be `final`, dependencies are obvious). In tests,
`@Autowired` on a field is fine and common.

---

## 4. Configuration and profiles

- **`application.yaml`** — settings for every environment.
- **`application-<profile>.yaml`** — extra settings loaded only when that *profile* is active, layered on top
  (and overriding) the shared file. We have `application-dev.yaml`; `prod` comes later.
- **Which profile is active?** `spring.profiles.default: dev` means "use dev when nobody chose a profile".
  Production will start with `SPRING_PROFILES_ACTIVE=prod`, and then dev settings are not loaded at all.
- **Environment variables override files.** Any setting can be given as an environment variable using *relaxed
  binding*: `spring.mail.host` ↔ `SPRING_MAIL_HOST`. This is how secrets (database password, JWT key) will reach
  production **without ever being committed** — important because this repository is public.

The settings we chose in `application.yaml`:

| Setting | Why |
|---|---|
| `spring.jpa.open-in-view: false` | By default Spring keeps the database session open until the HTTP response is written, which hides slow "lazy loading" queries in the web layer. Off = all database work happens inside the service, where we can see it. |
| `spring.jpa.hibernate.ddl-auto: validate` | Hibernate *could* create tables from the Java classes, but we want the schema written explicitly as SQL migrations (Flyway, from M1). Hibernate only checks that the classes match the tables, and refuses to start if they don't. |
| `hibernate.jdbc.time_zone: UTC` | Timestamps are stored in UTC regardless of the computer's time zone. |
| `spring.mail.host/port` (dev) | Send emails to Mailpit instead of the real world. |

---

## 5. Docker basics

- An **image** is a packaged, read-only template of software (`mysql:8.4`, `axllent/mailpit:v1.34`).
- A **container** is a running instance of an image — like a lightweight, isolated mini-computer.
- A **port mapping** `'3306:3306'` connects port 3306 on your Mac to port 3306 inside the container.
- A **volume** (`mysql-data`) stores data outside the container, so it survives when the container is removed.
- **Docker Compose** (`compose.yaml`) describes several containers that belong together and starts them with one
  command. **OrbStack** is the program that runs Docker on your Mac.

**Why pin versions?** `mysql:latest` could jump to a new major version one day and break the app without any change
on our side. `mysql:8.4` is MySQL's long-term-support line and only receives fixes.

### Spring Boot's Docker Compose support
Because of the `spring-boot-docker-compose` dependency, `./mvnw spring-boot:run` does this for you:
1. finds `compose.yaml` and runs `docker compose up`,
2. waits until the containers are ready,
3. recognises the MySQL container and **creates the database connection settings itself** (URL, user, password from
   the container's environment) — a *service connection*. That's why we wrote no `spring.datasource.*` settings,
4. stops the containers when the app stops (data stays in the volume).

### Testcontainers: real databases in tests
Tests shouldn't depend on your dev database (or on Docker Compose — it's skipped in tests). Instead,
`TestcontainersConfiguration` starts a **fresh, throwaway MySQL** on a random port. `@ServiceConnection` does the same
job as above: it points the app at that container. A helper container called **Ryuk** removes everything after the
test run, even if the tests crash.

Useful commands:

| Command | What it does |
|---|---|
| `docker ps` | running containers |
| `docker ps -a` | all containers, including stopped ones |
| `docker compose up -d` / `docker compose stop` | start / stop the dev containers without the app |
| `docker compose down` | remove the containers (data stays in the volume) |
| `docker compose down -v` | remove containers **and the volume — deletes all dev data** |

---

## 6. A first look at Spring Security

Every HTTP request passes through Spring Security's **filter chain** before reaching our code. The chain decides:
*who is this?* (authentication) and *are they allowed?* (authorization).

```java
http
    .csrf(AbstractHttpConfigurer::disable)
    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
    .authorizeHttpRequests(auth -> auth
        .requestMatchers(PUBLIC_PATHS).permitAll()
        .anyRequest().authenticated())
    .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
```

- **Stateless:** no server-side session/cookie. Each request will carry a token (M1) that proves who it is.
- **CSRF off:** CSRF attacks trick a browser into sending its cookies to a site. We don't use cookies for login,
  so the protection isn't needed.
- **Rules are checked top to bottom:** Swagger UI, the OpenAPI JSON and `/error` are public; everything else needs
  a login. `/error` must be public, otherwise a real error (like a 404) would be hidden behind a 401.
- **401 vs 403:** `401 Unauthorized` = "I don't know who you are" (no or invalid token).
  `403 Forbidden` = "I know who you are, but you may not do this" (e.g. a USER trying to create a job — M1/M4).

**Swagger UI** (http://localhost:8080/swagger-ui.html) is generated by SpringDoc from our controllers. It's empty
("No operations defined in spec") until M1 adds endpoints.

---

## 7. Tests

```java
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTests {
    @Autowired
    private MockMvcTester mvc;

    @Test
    void otherUrlsNeedLogin() {
        assertThat(mvc.get().uri("/api/v1/users/me")).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
```

- **`@SpringBootTest`** starts the whole application (all beans) for the test.
- **`@Import(TestcontainersConfiguration.class)`** adds the throwaway MySQL. (The class had to become `public` so
  tests in other packages can import it.)
- **`@AutoConfigureMockMvc` + `MockMvcTester`** send fake HTTP requests straight into the app — no real network,
  but the full Spring Security filter chain and controllers run. `assertThat(...)` comes from **AssertJ** and reads
  like a sentence.
- **Context caching:** Spring reuses a started application between test classes *if their configuration is
  identical*. Our two test classes differ (`@AutoConfigureMockMvc`), so the app — and MySQL — start twice. In M1 we'll
  add a shared base class for API tests so they all reuse one context.

---

## 8. Git and GitHub

- **One commit per step**, with a message that says *what* changed (first line) and *why* (body). Look at the
  history with `git log --oneline` or IntelliJ's Git window (⌘9); see one commit with `git show <id>`.
- **`.gitignore`** keeps generated and personal files out: `target/`, `.idea/`, `HELP.md`.
- **Public repository** = anyone can read the code *and the full history*. A secret committed once stays in the
  history even after you delete the file, so secrets never go into the repo — only environment variables.
- **`git push`** sends your commits to GitHub (`origin` is the name of the remote; `main` the branch).
- **SSH:** git talks to GitHub over SSH using your key `~/.ssh/id_ed25519`. The first push failed with
  *"Host key verification failed"*: your Mac had never seen GitHub's server before. We added GitHub's official host
  keys to `~/.ssh/known_hosts` (normally SSH asks you to type "yes" once).

### GitHub Actions (CI)
`.github/workflows/ci.yml` tells GitHub: *on every push to `main` and every pull request, take an Ubuntu machine,
check out the code, install Java 25, and run `./mvnw verify`.* GitHub's machines have Docker, so the Testcontainers
tests run there too. The result appears as ✅ or ❌ next to each commit on GitHub and in the **Actions** tab.
This is **Continuous Integration**: every change is automatically built and tested, so a broken build is noticed
immediately, not weeks later.

---

## 9. Things that went wrong (and what they teach)

| What happened | Lesson |
|---|---|
| IntelliJ's New Project wizard created a **Gradle** project | The wizard's default build tool isn't Maven — always check the "Build system" field. Gradle (`build.gradle`, `./gradlew`) is an equally valid alternative; we chose Maven. |
| `Port 8080 was already in use` | Only one program can listen on a port. The app was already running from IntelliJ. `lsof -nP -iTCP:8080 -sTCP:LISTEN` shows who's using a port. |
| `Host key verification failed` on push | SSH refuses to talk to an unknown server, to protect you from impostors. Trusting the server's key once fixes it. |
| `WARN No migrations found` | Normal: Flyway has nothing to run until M1 adds `V1__...sql`. |
| `Could not transfer metadata ... 401` during the build | Harmless: the Flyway MySQL library lists two extra download sites that need a login; Maven skips them. |

---

## Cheat sheet

```bash
./mvnw spring-boot:run            # start the app (+ MySQL + Mailpit)
./mvnw verify                     # build and run all tests
open http://localhost:8080/swagger-ui.html   # API docs
open http://localhost:8025        # Mailpit inbox
docker ps                         # running containers
git log --oneline                 # history
```

**Next — M1 Accounts & auth:** the first Flyway migration (accounts, users, companies), JPA entities and repositories,
registration, email verification through Mailpit, login with a JWT, and role rules in `SecurityConfig`.
