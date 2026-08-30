# Low-Level Design

## 1. Schema

All tables use a UUID primary key (`GenerationType.UUID`, assigned by Hibernate at persist time —
no DB-side default needed), an `Instant created_at`/`updated_at` pair (Spring Data JPA auditing),
and a `bigint version` column for optimistic locking (`@Version`, applied to every aggregate, not
just `tasks` — cheap insurance against lost updates on any entity).

| Table | Key columns | Indexes | Notes |
|---|---|---|---|
| `users` | `email`, `password_hash`, `status`, `global_role`, `failed_login_attempts`, `locked_until` | unique `lower(email)` | Case-insensitive email uniqueness/login lookup |
| `teams` | `name`, `slug`, `created_by` | unique `slug`, `created_by` | `slug` auto-generated, suffixed on collision |
| `team_members` | `team_id`, `user_id`, `role` | unique `(team_id, user_id)`, `user_id` | Composite unique index doubles as the O(1) "is member" lookup |
| `team_invitations` | `team_id`, `invited_email`, `token`, `role`, `status`, `expires_at` | unique `token`, `team_id`, `invited_email` | Token-based accept/decline, no login required to view the invite |
| `tasks` | `team_id`, `title`, `description`, `status`, `priority`, `due_date`, `assignee_id`, `creator_id`, `ai_generated_description` | `team_id`; `assignee_id`; `creator_id`; **`(team_id, status, due_date)`**; **`(assignee_id, status)`**; `due_date`; `created_at`; GIN on `search_vector` | See §2 for the composite-index rationale and §3 for full-text search |
| `comments` | `task_id`, `author_id`, `body`, `edited` | `(task_id, created_at)`, `author_id` | Ordered-pagination-friendly composite index |
| `attachments` | `task_id`, `uploaded_by`, `file_name`, `content_type`, `size_bytes`, `storage_key` | `task_id`, `uploaded_by` | `storage_key` is opaque to the API — see StorageService |
| `notifications` | `recipient_id`, `type`, `related_entity_type/id`, `payload jsonb`, `is_read` | **`(recipient_id, is_read, created_at DESC)`** | Backs the unread-inbox query directly |
| `refresh_tokens` | `user_id`, `token_hash`, `expires_at`, `revoked`, `replaced_by_id` | unique `token_hash`, `user_id` | Only the SHA-256 hash is stored; raw token exists only in the response payload |
| `audit_log` | `actor_id`, `entity_type`, `entity_id`, `action`, `diff jsonb` | `(entity_type, entity_id)`, `actor_id`, `created_at` | Not FK-constrained to source tables — must survive deletion of the audited row |

## 2. Index Rationale (the ones worth explaining)

- **`idx_tasks_team_status_due_date (team_id, status, due_date)`**: the primary "board view"
  query is "tasks in this team, filtered by status, ordered/filtered by due date." Equality
  predicates (`team_id`, `status`) are leftmost, range/sort column (`due_date`) last — standard
  composite-index ordering so the index serves both the filter and the sort.
- **`idx_tasks_assignee_status (assignee_id, status)`**: backs `GET /tasks/me?status=...`.
- **`idx_users_email_lower`**: login is by email; case-insensitive uniqueness must be enforced
  at the index level, not just in application code, or a race between two concurrent
  registrations with differently-cased emails could both succeed.
- **`idx_notifications_recipient_read_created`**: the notification inbox query
  (`recipient_id = ? AND is_read = ? ORDER BY created_at DESC`) is answered entirely from this
  index without a separate sort step.

## 3. Full-Text Search

`tasks.search_vector` is a Postgres **generated column**:

```sql
ALTER TABLE tasks ADD COLUMN search_vector tsvector
    GENERATED ALWAYS AS (
        to_tsvector('english', coalesce(title, '') || ' ' || coalesce(description, ''))
    ) STORED;
CREATE INDEX idx_tasks_search_vector ON tasks USING GIN (search_vector);
```

**Implementation note / trade-off**: the task-listing endpoint's `search` parameter is currently
implemented as a `LOWER(title) LIKE %term%` / `LOWER(description) LIKE %term%` predicate inside
`TaskSpecification`, composed with every other dynamic filter (status, assignee, priority,
due-date range) via the JPA Criteria API. This is correct and portable, but a leading-wildcard
`LIKE` cannot use the GIN index above — it's a full scan of matching rows. The `search_vector`
column and GIN index exist and are ready for a dedicated relevance-ranked search path
(`search_vector @@ to_tsquery(...)`, ordered by `ts_rank`), which is straightforward to add as a
native-query fast path when search-only (no other filters) queries need to scale past what the
composite-filter `LIKE` predicate can handle. Wiring the JPA Criteria API directly to the
Postgres `@@` operator requires a custom Hibernate `FunctionContributor`; deferred as a documented
follow-up rather than added here, to keep the query composition logic in one place.

## 4. Keyset (Cursor) Pagination

The task-listing endpoint supports three whitelisted, keyset-safe sort fields —
`TaskSortField.{CREATED_AT, DUE_DATE, PRIORITY}` — each providing a single `Comparable` key
expression used for **both** the `ORDER BY` and the cursor boundary predicate:

- `CREATED_AT` / `DUE_DATE`: the column itself (`Instant`).
- `PRIORITY`: a `CASE` expression mapping the enum to a severity rank (`URGENT=4 … LOW=1`), since
  the enum's `STRING`-mapped column would otherwise sort alphabetically (`HIGH, LOW, MEDIUM,
  URGENT`) — wrong for a "sort by priority" UX, and inconsistent with any rank-based cursor.

The cursor itself (`CursorUtils`) is a base64-encoded `(sortValue, id)` tuple. The boundary
predicate is `(key > cursorValue) OR (key = cursorValue AND id > cursorId)` (flipped to `<` for
descending), so pagination is stable under concurrent inserts — unlike `OFFSET n`, which both
degrades with page depth and can skip/duplicate rows if the underlying set changes between pages.
`DUE_DATE`-sorted listings additionally filter out `NULL` due dates, since a keyset comparison has
no well-defined position for them.

The `ORDER BY` is set directly on the `CriteriaQuery` inside `TaskSpecification.build(...)`
(rather than via a separate Spring Data `Sort`) specifically so `PRIORITY`'s `CASE`-expression
rank is used consistently for both ordering and the cursor predicate — passing an unsorted
`Pageable` avoids Spring Data silently overwriting that explicit order.

## 5. Security

### Auth flow

- **Access token**: JWT (HS256), 15-minute default TTL, claims `sub` (user id), `email`, `jti`,
  `iss`. Stateless — no server-side session/lookup needed to validate.
- **Refresh token**: opaque random 64-byte value; only its SHA-256 hash is persisted
  (`RefreshToken.tokenHash`). On `/auth/refresh`, the presented token is hashed and looked up;
  if valid, it is marked `revoked` and a new one issued (`replacedById` chains them). Presenting
  an already-revoked token revokes the *entire* chain for that user — a strong signal of token
  theft, and the standard mitigation for it.
- **Account lockout**: 5 failed attempts locks the account for 15 minutes
  (`User.failedLoginAttempts` / `lockedUntil`), reset on successful login.
- **Rate limiting**: `RateLimitingFilter` (bucket4j, in-memory token bucket keyed by
  `path + client IP`) on `/auth/login` and `/auth/register` only — 5 requests/minute by default,
  configurable via `taskmaster.security.rate-limit.*`.

### Authorization

- **Global role** (`User.globalRole`: `USER`/`SYSTEM_ADMIN`) is reserved for future
  platform-level admin endpoints — it does not gate team/task actions.
- **Team-scoped RBAC** (`TeamMembership.role`: `OWNER` > `ADMIN` > `MEMBER`) gates everything
  else, enforced two ways depending on whether the controller method has `teamId` as a path
  variable:
  - Where it does: `@RequireTeamRole(min = ...)` (custom annotation) +
    `TeamRoleAuthorizationAspect` (AspectJ `@Around`) resolves `teamId` from the method's
    parameter names (Chain of Responsibility: JWT filter → this aspect → controller/service body)
    and calls `TeamSecurity.hasRole`. `@PreAuthorize("@teamSecurity.isMember(...)")` is used for
    plain membership checks.
  - Where it doesn't (task/comment/attachment endpoints keyed by their own id, not `teamId`):
    the service method itself resolves the owning team from the loaded entity and calls
    `TeamSecurity` directly (e.g. `TaskService.assertCanModify`: creator, or team `ADMIN`+, may
    edit/delete; any member may assign/comment).
- `TeamSecurity.roleOf(teamId, userId)` is `@Cacheable` (see §6) since it's evaluated on nearly
  every authenticated request.

## 6. Caching

| Cache | Key | TTL / size | Populated by | Evicted by |
|---|---|---|---|---|
| `userProfiles` | `userId` | 10m / 10k | `UserService.getProfile` | `UserService.updateProfile` |
| `teamMembership` | `teamId:userId` | 5m / 50k | `TeamSecurity.roleOf` | `TeamMembershipChangedEvent` listener |
| `teamDetails` | `teamId` | 15m / 5k | `TeamService.getTeam` | `TeamUpdatedEvent` listener |
| `taskById` | `taskId` | 2m / 20k | `TaskService.getTask` | every mutating `TaskService` method |

Never cached: task listings/search (too many filter/sort/cursor combinations, and staleness
directly breaks "show me my open tasks"), comments/attachments (collaboration needs freshness),
notifications (must reflect real-time state). Eviction listeners (`CacheInvalidationListener`)
run **synchronously** on the publishing event (not `@Async`), specifically to avoid a race where
a concurrent request could repopulate a soon-to-be-stale cache entry in the gap between publish
and an async evict.

## 7. Async / Multithreading

Three independently-sized `ThreadPoolTaskExecutor` beans (`AsyncConfig`), never one shared pool:

| Executor | Core/Max/Queue | Rejection policy | Workload |
|---|---|---|---|
| `notificationExecutor` | 4/16/500 | CallerRuns | Notification persistence + STOMP push |
| `aiProviderExecutor` | 2/5/50 | Abort (caller catches → falls back to NoOp) | External AI HTTP calls |
| `attachmentExecutor` | 2/8/200 | CallerRuns | Reserved for future post-upload processing |

All are bound to Micrometer (`ExecutorServiceMetrics`) for `/actuator/prometheus`. Every executor
uses `MdcTaskDecorator` so the request's correlation id survives onto the worker thread's log
lines. Domain events carry **IDs only, never entities** — `TaskNotificationEventListener` opens
its own `@Transactional` unit of work per handler and re-fetches what it needs, because the
originating request's Hibernate session is already closed by the time an
`@TransactionalEventListener(phase = AFTER_COMMIT)` fires (`spring.jpa.open-in-view=false`
enforces this isn't accidentally masked). `NotificationService.createAndPush` runs inside that
same transaction, so the persisted `Notification` row and the (best-effort) live push both happen
within one already-async unit of work — a failure to push over WebSocket is caught and logged,
never allowed to roll back the persisted notification.

## 8. API Contract Summary

Base path `/api/v1`, bearer JWT auth on everything except `/auth/*`, `/ws/**`, and the
OpenAPI/Actuator health endpoints (see `SecurityConfig`). Errors are RFC 7807 `ProblemDetail`
(title, detail, status, instance, plus `timestamp` and `correlationId` extension properties) via
`GlobalExceptionHandler`. Full request/response shapes are generated at runtime by springdoc —
this table is the map, not the territory:

| Method | Path | Notes |
|---|---|---|
| POST | `/auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/auth/logout-all` | |
| GET/PATCH | `/users/me` | |
| POST | `/users/me/change-password` | |
| GET | `/users/{userId}` | |
| POST/GET | `/teams` | |
| GET/PATCH/DELETE | `/teams/{teamId}` | |
| GET | `/teams/{teamId}/members` |
| PATCH/DELETE | `/teams/{teamId}/members/{userId}` | |
| POST/GET | `/teams/{teamId}/invitations` | |
| DELETE | `/teams/{teamId}/invitations/{id}` | |
| POST | `/invitations/{token}/accept`, `/invitations/{token}/decline` | |
| POST/GET | `/teams/{teamId}/tasks` | filters: `status,assigneeId,priority,dueDateFrom,dueDateTo,search,sort,direction,cursor,size` |
| GET | `/tasks/me` | same filters, team-agnostic |
| GET/PATCH/DELETE | `/tasks/{taskId}` | PATCH requires `version` (optimistic lock) |
| PATCH | `/tasks/{taskId}/status`, `/tasks/{taskId}/assign` | |
| POST/GET | `/tasks/{taskId}/comments` | |
| PATCH/DELETE | `/comments/{commentId}` | |
| POST/GET | `/tasks/{taskId}/attachments` | multipart upload |
| GET | `/attachments/{id}/download` | |
| DELETE | `/attachments/{id}` | |
| GET/PATCH/DELETE | `/notifications`, `/notifications/{id}/read`, `/notifications/read-all`, `/notifications/{id}` | |
| GET | `/ai/status` | |
| POST | `/ai/suggest-description` | not persisted |
| WS | `/ws` (STOMP) | `/user/queue/notifications` (private), `/topic/teams/{teamId}` (broadcast) |
