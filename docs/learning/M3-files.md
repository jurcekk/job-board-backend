# M3 — Files

**Goal of M3:** users can upload a CV (PDF, max 5 MB), download it and delete it; companies can upload a logo
(PNG, JPEG or WebP, max 2 MB) that anyone can see. Files are stored safely, and the database and the disk never
disagree about which files exist.

**What exists after M3** (new or changed files only):

```
src/main/resources/db/migration/V6__create_stored_files.sql   stored_files; users.cv_file_id; companies.logo_file_id
src/main/java/com/jobboard/file/
├── StorageService.java        the interface: store / load / delete by key
├── LocalStorageService.java   the implementation: a folder (app.storage.root, ./uploads in dev)
├── StoredFile(.java, Repository)   what we know about a file (name, type, size, owner)
├── FileKind.java              CV and LOGO: size limit + allowed formats, recognized by their first bytes
├── FileService.java           checks uploads, keeps disk and database in step (transaction hooks)
├── FileInfo, FileDownload     what clients see; streaming responses
└── FileRejectedException      400 / 413 / 415
src/main/java/com/jobboard/user/     CvController, UserCvService          PUT/GET/DELETE /users/me/cv
src/main/java/com/jobboard/company/  CompanyLogoController, CompanyLogoService
                                     PUT/DELETE /companies/me/logo, public GET /companies/{id}/logo
```

---

## 1. Interfaces and polymorphism: `StorageService`

```java
public interface StorageService {
    void store(String key, InputStream content);
    Resource load(String key);
    void delete(String key);
}

@Service
public class LocalStorageService implements StorageService { ... }   // a folder on this machine
```
- An **interface** is a promise: "whatever I am, I can do these three things". `FileService` depends on the interface,
  never on `LocalStorageService`.
- Spring injects the only bean that implements it. When the app moves to cloud storage (S3) later, we write an
  `S3StorageService implements StorageService` and switch which one is a bean (for example per profile). No caller
  changes. That's **polymorphism**: one type, several interchangeable implementations.
- It also keeps tests simple: `LocalStorageServiceTests` uses JUnit's `@TempDir`, a fresh folder per test.

## 2. The bytes are not in the database

The file **contents** go to storage; the `stored_files` table holds **facts about** the file: owner, original name,
type, size, and `storage_key` — the name on disk. Databases *can* store files (BLOB columns), but they get big, backups
get slow, and the bytes can't be served by a CDN. The usual split is metadata in SQL, bytes in a file store.

## 3. Never trust the client

An upload brings three things the client chooses freely: the **filename**, the **Content-Type** and the **bytes**.
- **The name on disk is ours:** a random UUID. A file called `../../etc/passwd` or `cv.pdf; rm -rf /` can't affect
  where or how it's stored. (`LocalStorageService` also refuses any key that would resolve outside its folder —
  defense in depth.) The original name is kept only for display, cleaned of folders and control characters.
- **The format is detected from the content:** each format starts with a fixed **magic number** — `%PDF-` for PDF,
  `89 50 4E 47 0D 0A 1A 0A` for PNG, `FF D8 FF` for JPEG, `RIFF....WEBP` for WebP. `FileKind` reads the first
  12 bytes. An HTML page renamed to `cv.pdf` and sent as `application/pdf` is refused with **415**. We then serve the
  file with *our* detected type, never the client's.
- **The size is limited twice:** Spring's `multipart.max-file-size: 5MB` stops anything bigger while the request is
  still being read (413 before our code runs); `FileKind` applies the per-kind limit (2 MB for logos).
- Spring Security adds `X-Content-Type-Options: nosniff` to every response, so browsers don't second-guess our
  Content-Type either.

| Problem | Status |
|---|---|
| empty file, or no part named `file` | 400 |
| bigger than the limit | 413 Content Too Large |
| not a PDF / PNG / JPEG / WebP | 415 Unsupported Media Type |

## 4. Multipart uploads

HTML file inputs send **`multipart/form-data`**: the body is split into named parts, each with its own headers.
```java
@PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
public FileInfo upload(@AuthenticationPrincipal Jwt jwt, @RequestPart("file") MultipartFile file) { ... }
```
`MultipartFile` gives the original filename, the size and an `InputStream`. From the command line:
`curl -X PUT -H "Authorization: Bearer $T" -F "file=@cv.pdf" http://localhost:8080/api/v1/users/me/cv`.
In tests: `mvc.put().uri(...).multipart().file(new MockMultipartFile("file", "cv.pdf", "application/pdf", bytes))`.
(Careful: MockMvc never goes through Tomcat, so the 5 MB server limit can only be seen in a real run. I checked it with
curl: a 6 MB upload gets a 413 in our usual error format.)

## 5. Streaming downloads

```java
return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.getContentType()))
        .contentLength(file.getSizeBytes())
        .header(CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name, UTF_8).build().toString())
        .body(resource);   // a Resource: Spring copies it to the response in small chunks
```
- Returning a **`Resource`** instead of a `byte[]` means the file is streamed: a 5 MB CV never sits in memory whole.
- **`Content-Disposition: attachment`** = "save as" (CV); **`inline`** = "show it" (logo in an `<img>`).
  The filename is encoded per RFC 5987 (`filename*=UTF-8''My%20CV.pdf`), so names with spaces, accents, quotes or line
  breaks can't break the header.

## 6. Caching the public logo

```
Cache-Control: max-age=300, public
ETag: "1e102f69-2b8a-4e79-a1bb-59b89aae875a"
```
- **`Cache-Control`**: browsers and proxies may reuse the image for 5 minutes without asking.
- **`ETag`**: a fingerprint of this exact file (its storage key; a new upload gets a new key). After 5 minutes the
  browser asks `If-None-Match: "<etag>"`; if the logo hasn't changed, Spring answers **304 Not Modified** with no body.
- The rule order in `SecurityConfig` matters: `/companies/me/**` (COMPANY only) comes **before**
  `GET /companies/*/logo` (public), so `me` is never treated as a public company id.

## 7. Two systems, one outcome: transaction hooks

A database transaction can be rolled back; a file written to disk can't. `FileService` keeps them in step:

| Action | Database | Disk |
|---|---|---|
| store | INSERT the row (rolled back on failure) | write the bytes **now**; **if the transaction rolls back**, delete them again |
| delete | DELETE the row | delete the bytes **only after the commit** |

```java
TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
    @Override public void afterCommit() { storage.delete(key); }
});
```
The order is chosen so that the worst possible outcome of a crash is an **orphan file** (bytes with no row — wasted
space, harmless), never a **dangling row** (a row whose file is gone — a broken download). Replacing a CV uses both: the
new file is stored, the old row deleted, and the old bytes removed only once everything has committed.

(It's the same idea as M1's `@TransactionalEventListener` for emails: "do the outside-world thing only after the
database is sure".)

## 8. Mapping the file references

`users.cv_file_id` and `companies.logo_file_id` are plain foreign keys to `stored_files`, mapped as
`@ManyToOne(fetch = LAZY) StoredFile cv`. Many-to-one rather than one-to-one, because in M6 an application will point
to the CV it was sent with, so one file can be referenced from several rows. `ON DELETE SET NULL` means deleting a file
row clears the reference instead of failing.

## 9. Tests

- **Unit tests:** `FileRulesTests` (magic numbers, filename cleaning), `LocalStorageServiceTests` (`@TempDir`, path
  escape attempts).
- **API tests:** uploads go to `target/test-uploads` (set with `@SpringBootTest(properties = ...)` in `ApiTestBase`),
  emptied before each test; tests check the files on disk too — "replacing the CV deletes the old file" is checked by
  looking at the folder.
- A fake PDF (`<html><script>...` named `cv.pdf`) must get 415 and leave **no** file behind.

## 10. Things to notice

| What | Lesson |
|---|---|
| My first `FileKind.startsWith` had a useless `Arrays.stream(...).allMatch(x -> true)` | Read your own code once more before running it; simpler is easier to trust. |
| On first start after M2/M3, the log shows "Migrating schema to version 2 ... 6" | Flyway applies every new migration in order, exactly once, to your existing dev database. |

---

## Cheat sheet

```bash
B=http://localhost:8080/api/v1; T='Authorization: Bearer <accessToken>'
curl -X PUT -H "$T" -F "file=@cv.pdf" $B/users/me/cv          # upload (multipart)
curl -H "$T" -OJ $B/users/me/cv                                # download, keeping the original name
curl -X PUT -H "$T" -F "file=@logo.png" $B/companies/me/logo
curl -I $B/companies/<id>/logo                                 # public; shows Cache-Control and ETag
ls uploads/                                                    # the files, under UUID names
```

**Next — M4 Job postings:** companies create jobs as drafts, edit, publish (with rules), close and delete them;
anyone can see published jobs and a company's public page.
