# High-Level Design

## Bounded Modules

| Module | Responsibility | Depends on |
|---|---|---|
| `auth` | Registration, login, token refresh/rotation, logout, password change | `user`, `security` |
| `user` | Profile read/update | — |
| `team` | Teams, memberships, role management, invitations | `user`, `event` |
| `task` | Task CRUD, filtering/sorting/search, status/assignment lifecycle | `team`, `user`, `event` |
| `comment` | Threaded comments on tasks | `task`, `user`, `event` |
| `attachment` | File upload/download/delete, storage abstraction | `task`, `user`, `event` |
| `notification` | Persisted inbox + real-time push, due-soon scheduler | `event`, `task`, `websocket` |
| `ai` | Pluggable task-description generation | — (deliberately has no dependency on `task`, so it can be called pre-creation) |
| `security` | JWT issuing/validation, team-role authorization (`TeamSecurity`, `@RequireTeamRole`) | `user`, `team` (read-only) |
| `common` | Cross-cutting: base entity, exceptions, caching config, async config, correlation ID, pagination | — |
| `event` | Domain event records shared between publishers (task/team/comment/attachment services) and the notification/cache-invalidation listeners | — |

Dependency direction is one-way: business modules depend on `common`/`security`/`event`, never
the reverse, and `notification` is the only module that depends on multiple other business
modules (by design — it's the integration point for cross-cutting side effects).

## Major Flows

### 1. Registration / Login

```
Client → AuthController → AuthService
  register: validate uniqueness → hash password → save User
            → create RefreshToken (hashed) → issue JWT access token
  login:    load User by email → check lockout → verify password (BCrypt)
            → reset failure counter → issue tokens
  refresh:  hash presented token → look up RefreshToken → verify active
            → revoke old, issue new (rotation) → issue new access token
            (reuse of an already-revoked token revokes the entire chain)
```

### 2. Task Lifecycle

```
Client → TaskController → TaskService (@Transactional)
  create/update/assign/status-change:
    load Task (+ authorization check: creator, or team ADMIN/OWNER)
    mutate → save (optimistic lock via @Version)
    publish domain event (TaskCreatedEvent / TaskAssignedEvent / TaskStatusChangedEvent / TaskUpdatedEvent)
  ↓ (after commit)
  TaskNotificationEventListener (@Async notificationExecutor)
    re-fetch Task in its own transaction (never touch entities across threads)
    resolve recipients (assignee + creator, minus the actor)
    NotificationService.createAndPush → persist Notification row → best-effort STOMP push
```

### 3. Comment Added

```
Client → CommentController → CommentService → save Comment → publish CommentAddedEvent
  ↓ (after commit, async)
  TaskNotificationEventListener.onCommentAdded
    recipients = task.assignee + task.creator + all prior comment authors, minus the actor
    one Notification per recipient
```

### 4. Real-Time Delivery

```
Browser ⇄ /ws (SockJS) ⇄ STOMP CONNECT with Authorization: Bearer <JWT>
  StompAuthChannelInterceptor validates the JWT and attaches a Principal to the session
Server → NotificationPublisher.pushToUser(userId, notification)
  → SimpMessagingTemplate.convertAndSendToUser → /user/{userId}/queue/notifications
  (delivery is best-effort; the Notification row already persisted is the source of truth
   an offline client reads via GET /api/v1/notifications on reconnect)
```

### 5. Due-Soon Reminders

```
DueSoonReminderScheduler (@Scheduled cron, every 15 min by default)
  → TaskRepository.findDueSoon(now, now+window, excludingTerminalStatuses)
  → for each task: NotificationService.createIfNotRecentlyNotified(...)
       (dedup check against existing TASK_DUE_SOON notifications within the window,
        so the same task isn't re-notified every scan interval)
```

### 6. AI-Assisted Description

```
Client → POST /api/v1/ai/suggest-description {title, hints}
  → AiSuggestionService.suggestDescription
      → activeGenerator (Strategy, selected by taskmaster.ai.provider) .generateDescription(...)
        runs on aiProviderExecutor with a timeout
      on success: return generated text (NOT persisted)
      on timeout/error: fall back to NoOpContentGenerator's templated text
  Client shows the suggestion; user accepts/edits it and submits the normal
  POST /teams/{teamId}/tasks or PATCH /tasks/{taskId} call to actually save it.
```

## Deployment View

```
                     ┌────────────────────────┐
                     │        docker-compose    │
                     │                          │
   :8080  ───────────▶  app (Spring Boot jar)   │
                     │     - REST API           │
                     │     - STOMP /ws          │
                     │     - Flyway on startup  │
                     │                          │
                     │           │              │
                     │           ▼              │
   :5432  ◀───────────  postgres (16-alpine)    │
                     │     - named volume        │
                     │       (postgres-data)     │
                     └────────────────────────┘

app also mounts a named volume (attachments-data) at /app/uploads for the local-disk
StorageService implementation.
```

Single instance today (see ARCHITECTURE.md's "Scale-Out Path" for what changes if that stops
being true). CI builds and tests the jar and Docker image on every push to `main`
(`.github/workflows/ci.yml`).
