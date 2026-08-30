# Implementation Plan (as delivered)

This documents the phased build of TaskMaster's backend and the scope decisions made along the
way, so the reasoning survives even as the code evolves.

## Confirmed Decisions

- **Stack**: Java 21 + Spring Boot 3.3, Maven, single module, package-by-feature.
- **Database**: PostgreSQL 16, Flyway-managed schema.
- **Optional extensions**: both fully implemented — real-time WebSocket notifications, and a
  pluggable AI task-description generator (defaults to a zero-dependency `noop` provider; a real
  `openai` provider is available behind a config flag).

## Phases

1. **Project scaffold** — `pom.xml`, `application*.yml` profiles (`local`/`docker`/`prod`/`test`),
   Logback profiles, `.gitignore`.
2. **Persistence foundation** — `BaseEntity` (UUID id, audit timestamps, optimistic-lock
   version), Flyway `V1__init_schema.sql` (all tables/FKs/base indexes) and
   `V2__search_indexes.sql` (generated `tsvector` + GIN).
3. **Security & auth** — JWT issuing/validation, refresh-token rotation with reuse detection,
   BCrypt hashing, account lockout, `GlobalExceptionHandler`, bucket4j rate limiting on
   login/register.
4. **Teams & RBAC** — teams, memberships, invitations; `TeamSecurity` (cached) +
   `@RequireTeamRole`/`TeamRoleAuthorizationAspect` for declarative team-role checks.
5. **Task management** — CRUD, `TaskSpecification` (dynamic filters), keyset-paginated listing
   with a rank-aware `PRIORITY` sort, optimistic locking, domain events on every mutation.
6. **Collaboration** — comments; attachments with a storage abstraction (local disk today,
   S3-ready interface).
7. **Notifications (real-time)** — `AsyncConfig` executors, `@TransactionalEventListener
   (AFTER_COMMIT)` handlers, STOMP/WebSocket with JWT-authenticated CONNECT, due-soon scheduler
   with notification dedup.
8. **AI feature** — `AiContentGenerator` Strategy (`noop` default, `openai` adapter),
   timeout + fallback wiring, `/ai/status` + `/ai/suggest-description`.
9. **Observability** — correlation-ID filter + MDC propagation into async threads, Actuator,
   Micrometer executor metrics, OpenAPI/Swagger.
10. **Testing** — 240 tests: unit tests for every service/filter/listener/mapper-adjacent class,
    a WireMock contract test for the AI HTTP adapter, and a Testcontainers-backed integration
    suite covering every resource's full HTTP surface (including authorization-denied and
    not-found paths). **100% JaCoCo line coverage**, enforced by `mvn verify` (see "Test Coverage"
    below for how, and what's deliberately excluded).
11. **Containerization & CI** — multi-stage `Dockerfile`, `docker-compose.yml`, GitHub Actions
    workflow (build/test/lint/dependency-check).
12. **Documentation** — this file plus `ARCHITECTURE.md`, `HLD.md`, `LLD.md`,
    `PROJECT_STRUCTURE.md`, and a rewritten `README.md`.

## Scope Decisions Worth Flagging

- **Full-text search**: the `search` query parameter is implemented as an `ILIKE`-style
  predicate composed with every other dynamic filter via the JPA Criteria API, so filter + search
  + sort + pagination all compose freely. The `tsvector`/GIN index from `V2` migration exists and
  is ready for a dedicated relevance-ranked search fast path; wiring it into the same composed
  query requires a custom Hibernate function contributor for the Postgres `@@` operator, which is
  documented as a follow-up in `LLD.md` §3 rather than added, to avoid two divergent
  query-building code paths.
- **Comment "prior commenters" notification fan-out**: implemented by loading all comments for
  the task to find distinct prior authors. Fine at the "a task has some comments" scale this
  system targets; would need a dedicated `SELECT DISTINCT author_id` query if comment volume per
  task grew very large.
- **Team invitation / member-joined notifications**: `NotificationType` defines
  `TEAM_INVITATION`/`MEMBER_JOINED`, but they aren't wired to a listener yet — an invitation is
  sent by email address, which may not correspond to a registered `User` (and therefore no valid
  `recipient_id`) until the invite is accepted. Wiring these fully implies an email-delivery
  integration, which is out of scope for this backend-only exercise.
- **Audit log**: the `audit_log` table and index exist in the schema (per the "optimized DB
  design" requirement) but no service writes to it yet — it's provisioned for whichever module
  needs auditable diffs first, rather than bolted on generically before a real consumer exists.
- **Multi-instance scale-out** (Redis cache, WebSocket broker relay): deliberately not built,
  since the target deployment is single-instance; the swap points are documented in
  `ARCHITECTURE.md`'s "Scale-Out Path" so it's a config change, not a rewrite, when needed.

## Test Coverage

`mvn verify` enforces **100% JaCoCo line coverage** (`pom.xml`'s `jacoco-maven-plugin` `check`
execution, `minimum=1.00`, `haltOnFailure=true`) — not as a vanity number, but because closing the
gap from an initial 40% surfaced seven real bugs (below). Getting there honestly relies on three
things, all narrow and documented at the point they're used:

1. **`lombok.config`** (`lombok.addLombokGeneratedAnnotation = true`) tags Lombok-generated
   getters/setters/builders/equals/hashCode with `@lombok.Generated`, which JaCoCo's built-in
   filter excludes automatically (active since JaCoCo 0.8.2, no extra config). This is boilerplate
   exclusion, not logic exclusion — every hand-written line is still counted.
2. **Two class-level `pom.xml` excludes**: `TaskMasterApplication` (the `main` method starts a
   real embedded server and is never invoked by the test framework — `SpringBootTest` boots the
   context through a different path) and MapStruct's generated `*MapperImpl` classes (compiler
   output, no hand-written branching logic).
3. **One test-only exception, not a `pom.xml` exclude**: `TokenHasher`'s
   `catch (NoSuchAlgorithmException)` wraps a checked exception that `MessageDigest.getInstance
   ("SHA-256")` declares but can never actually throw — SHA-256 is a mandatory algorithm per the
   JCA Standard Algorithm Names spec, guaranteed on every conforming JVM. It's still covered (via
   `Mockito.mockStatic(MessageDigest.class)` in `TokenHasherTest`) rather than excluded, since
   static-mocking it is straightforward and doesn't require touching production code.

Genuinely dead/unused code found along the way was deleted rather than tested around:
`RateLimitExceededException` (defined, never thrown — the rate limiter writes its 429 response
directly), `AuditorAwareImpl` and the `auditorAwareRef` wiring (nothing in the domain model uses
`@CreatedBy`/`@LastModifiedBy`, so Spring's auditing infrastructure never called it), the unused
`ResourceNotFoundException(String)` single-arg constructor, an unused `RateLimitProperties.Rule()`
no-arg constructor, and the `AuthenticationManager`/`DaoAuthenticationProvider` beans in
`SecurityConfig` (this app's auth is entirely custom-JWT; Spring Security's own provider machinery
was never invoked, and Spring logs a warning to that effect at startup if you leave it in).

### Bugs found by chasing coverage to 100%

Writing the tests needed to exercise every real line surfaced bugs that a lighter test pass had
missed — the main practical argument for pushing this far past "the important paths are covered":

- **Account lockout never actually engaged.** `AuthService` is class-level `@Transactional`, and
  Spring's default policy rolls back the *entire* transaction on any unchecked exception —
  including the `failedLoginAttempts` increment `login()` had just saved before throwing
  `UnauthorizedException` for a wrong password. Every failed attempt's counter increment was
  silently undone, so the account could never reach the lockout threshold. Fixed with
  `@Transactional(noRollbackFor = UnauthorizedException.class)` on `login()`.
- **Optimistic locking on task updates was a no-op.** `updateTask` called
  `task.setVersion(request.version())` on a managed entity before saving, expecting Hibernate to
  use that client-supplied value for its optimistic-lock check. Hibernate doesn't: it always
  compares against the version snapshot captured when the entity was loaded, ignoring later
  manual writes to `@Version` fields. A stale update always succeeded. Fixed by explicitly
  comparing `task.getVersion()` to `request.version()` before mutating anything, and throwing
  `ConflictException` on mismatch (the `save()` try/catch around
  `ObjectOptimisticLockingFailureException` stays as defense against a genuine concurrent race).
- **Attachment uploads to any task would have failed on first use.** `LocalDiskStorageService
  .store()` only called `Files.createDirectories` on the storage root, never on the per-task
  subdirectory (`storageKey` is `taskId/uuid-filename`) — every upload would have thrown
  `NoSuchFileException`. Never caught earlier because manual verification only exercised the
  golden path up through task completion, not attachments.
- **WebSocket authentication likely never actually attached the principal.**
  `StompAuthChannelInterceptor` used `StompHeaderAccessor.wrap(message)` to set the authenticated
  user on a CONNECT frame. `wrap()` builds a fresh accessor over a read view of the headers;
  mutations through it aren't guaranteed to propagate back onto the message that continues down
  the channel. Fixed with `MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class)`,
  which returns the actual mutable accessor bound to the in-flight message — the pattern Spring's
  own STOMP interceptor examples use for exactly this reason.
- **`BaseEntity.equals()` would call two different entity types equal** if they coincidentally
  shared a UUID, because it checked `instanceof BaseEntity` rather than exact class equality.
  Vanishingly unlikely with random UUIDs, but a real equals-contract violation. Fixed with a
  `getClass() != o.getClass()` check.
- **Declining a team invitation was unreachable** — the endpoint deliberately doesn't require
  login (an invitation token is the only credential needed, the same way an email "unsubscribe"
  link works), but `SecurityConfig` never permitted it, so every unauthenticated decline attempt
  got a 403 before reaching the controller. Fixed by permitting
  `POST /api/v1/invitations/*/decline` specifically (accept still requires auth, since it creates
  a membership tied to a user account).
- **A Testcontainers test-infrastructure bug, not app code, but worth recording**: the shared
  `PostgreSQL` container was declared with `@Container` in `AbstractIntegrationTest`. Even though
  the field is `static final` and inherited (one field, shared by every subclass), JUnit's
  `@Testcontainers` extension manages container lifecycle per test class — it would stop the
  container after one class's tests finished and start a *new* one (new random port) for the
  next, while Spring's cached `ApplicationContext` (reused across these classes since their
  configuration is identical) kept its `DataSource` pointed at the now-dead first container.
  Every test after the first integration test class failed with connection-refused errors that
  never recovered. Fixed with the documented "singleton container" pattern: start the container
  eagerly in a static initializer, outside `@Container`/`@Testcontainers` lifecycle management
  entirely; Testcontainers' Ryuk reaper still cleans it up at JVM exit regardless.

## User Story Coverage

| Story | Covered by |
|---|---|
| Create account | `POST /auth/register` |
| Log in securely | `POST /auth/login` |
| View/update profile | `GET/PATCH /users/me` |
| Create task (title/description/due date) | `POST /teams/{teamId}/tasks` |
| View tasks assigned to me | `GET /tasks/me` |
| Mark task completed | `PATCH /tasks/{taskId}/status` |
| Assign task to team member | `PATCH /tasks/{taskId}/assign` |
| Filter tasks by status | `GET .../tasks?status=...` |
| Search tasks by title/description | `GET .../tasks?search=...` |
| Comments and attachments on tasks | `/tasks/{taskId}/comments`, `/tasks/{taskId}/attachments` |
| Create team, invite members | `POST /teams`, `POST /teams/{teamId}/invitations` |
| Log out securely | `POST /auth/logout` |
| *(Optional)* Real-time notifications | STOMP `/ws` + persisted `/notifications` inbox |
| *(Optional)* AI-generated task descriptions | `POST /ai/suggest-description` |

## Verification

- `mvn verify` — 240 tests (unit + Testcontainers-backed integration against real PostgreSQL),
  JaCoCo report **with a 100% line-coverage gate that fails the build if violated**,
  Checkstyle/SpotBugs.
- `docker compose up --build` — brings up `app` + `postgres`; exercise the golden path via
  Swagger UI (`/swagger-ui.html`) or curl: register → login → create team → create task → assign
  → comment → attach file → mark complete → filter/search tasks → connect a second WebSocket
  session and observe a live notification → request an AI-suggested description.
- `GET /actuator/health` → `UP`; `GET /v3/api-docs` renders the full API surface.
