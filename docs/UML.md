# UML Diagrams

Diagrams are Mermaid, which renders natively on GitHub/GitLab and most Markdown viewers. This
file is the answer to "where's the UML" — `ARCHITECTURE.md`/`HLD.md` had prose/ASCII diagrams
but no formal class/sequence/ER diagrams; this file is that missing piece.

## 1. Domain Class Diagram

```mermaid
classDiagram
    class BaseEntity {
        <<abstract>>
        +UUID id
        +Instant createdAt
        +Instant updatedAt
        +Long version
    }

    class User {
        +String email
        +String passwordHash
        +String fullName
        +String avatarUrl
        +UserStatus status
        +GlobalRole globalRole
        +int failedLoginAttempts
        +Instant lockedUntil
        +isLocked() boolean
        +isActive() boolean
    }

    class RefreshToken {
        +String tokenHash
        +Instant expiresAt
        +boolean revoked
        +UUID replacedById
        +isActive() boolean
    }

    class Team {
        +String name
        +String slug
        +String description
    }

    class TeamMembership {
        +TeamRole role
        +Instant joinedAt
    }

    class TeamInvitation {
        +String invitedEmail
        +String token
        +TeamRole role
        +InvitationStatus status
        +Instant expiresAt
        +isExpired() boolean
    }

    class Task {
        +String title
        +String description
        +TaskStatus status
        +TaskPriority priority
        +Instant dueDate
        +boolean aiGeneratedDescription
        +changeStatus(TaskStatus) void
    }

    class Comment {
        +String body
        +boolean edited
    }

    class Attachment {
        +String fileName
        +String contentType
        +long sizeBytes
        +String storageKey
    }

    class Notification {
        +NotificationType type
        +String relatedEntityType
        +UUID relatedEntityId
        +Map payload
        +boolean read
    }

    class AuditLog {
        +String entityType
        +UUID entityId
        +String action
        +Map diff
    }

    BaseEntity <|-- User
    BaseEntity <|-- RefreshToken
    BaseEntity <|-- Team
    BaseEntity <|-- TeamMembership
    BaseEntity <|-- TeamInvitation
    BaseEntity <|-- Task
    BaseEntity <|-- Comment
    BaseEntity <|-- Attachment
    BaseEntity <|-- Notification

    User "1" --> "0..*" RefreshToken : owns
    User "1" --> "0..*" TeamMembership : belongs via
    Team "1" --> "0..*" TeamMembership : has
    Team "1" --> "0..*" TeamInvitation : issues
    Team "1" --> "0..*" Task : scopes
    User "1" --> "0..*" Task : creates
    User "0..1" --> "0..*" Task : assigned to
    Task "1" --> "0..*" Comment : has
    Task "1" --> "0..*" Attachment : has
    User "1" --> "0..*" Comment : authors
    User "1" --> "0..*" Attachment : uploads
    User "1" --> "0..*" Notification : receives
    AuditLog ..> "1" User : actor (no FK — survives deletion)
```

`AuditLog` is deliberately **not** modeled with a hard FK relationship in the ER diagram below —
see `docs/LLD.md` §1: it must outlive the rows it audits.

## 2. Entity-Relationship Diagram

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKENS : owns
    USERS ||--o{ TEAM_MEMBERS : "belongs via"
    TEAMS ||--o{ TEAM_MEMBERS : has
    TEAMS ||--o{ TEAM_INVITATIONS : issues
    TEAMS ||--o{ TASKS : scopes
    USERS ||--o{ TASKS : "creates (creator_id)"
    USERS |o--o{ TASKS : "assigned (assignee_id)"
    TASKS ||--o{ COMMENTS : has
    TASKS ||--o{ ATTACHMENTS : has
    USERS ||--o{ COMMENTS : authors
    USERS ||--o{ ATTACHMENTS : uploads
    USERS ||--o{ NOTIFICATIONS : receives

    USERS {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar status
        varchar global_role
        int failed_login_attempts
        timestamptz locked_until
    }
    TEAMS {
        uuid id PK
        varchar name
        varchar slug UK
        uuid created_by FK
    }
    TEAM_MEMBERS {
        uuid id PK
        uuid team_id FK
        uuid user_id FK
        varchar role
    }
    TEAM_INVITATIONS {
        uuid id PK
        uuid team_id FK
        varchar invited_email
        varchar token UK
        varchar status
    }
    TASKS {
        uuid id PK
        uuid team_id FK
        varchar title
        varchar status
        varchar priority
        timestamptz due_date
        uuid assignee_id FK
        uuid creator_id FK
        tsvector search_vector
    }
    COMMENTS {
        uuid id PK
        uuid task_id FK
        uuid author_id FK
        text body
    }
    ATTACHMENTS {
        uuid id PK
        uuid task_id FK
        uuid uploaded_by FK
        varchar storage_key
    }
    NOTIFICATIONS {
        uuid id PK
        uuid recipient_id FK
        varchar type
        jsonb payload
        boolean is_read
    }
    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        boolean revoked
    }
```

## 3. Sequence: Registration, Login, Token Refresh

```mermaid
sequenceDiagram
    actor Client
    participant AuthController
    participant AuthService
    participant DB as PostgreSQL

    Client->>AuthController: POST /auth/register
    AuthController->>AuthService: register(request)
    AuthService->>DB: existsByEmailIgnoreCase?
    DB-->>AuthService: false
    AuthService->>DB: save(User)
    AuthService->>DB: save(RefreshToken hash)
    AuthService-->>Client: 201 {accessToken, refreshToken}

    Client->>AuthController: POST /auth/login
    AuthController->>AuthService: login(request)
    AuthService->>DB: findByEmailIgnoreCase
    AuthService->>AuthService: check lockout, verify BCrypt hash
    AuthService->>DB: reset failedLoginAttempts
    AuthService-->>Client: 200 {accessToken, refreshToken}

    Client->>AuthController: POST /auth/refresh
    AuthController->>AuthService: refresh(request)
    AuthService->>DB: findByTokenHash(sha256(raw))
    alt token active
        AuthService->>DB: revoke old, save new (chained via replacedById)
        AuthService-->>Client: 200 {new accessToken, new refreshToken}
    else token already revoked/expired
        AuthService->>DB: revokeAllForUser (reuse = suspected theft)
        AuthService-->>Client: 401 Unauthorized
    end
```

## 4. Sequence: Task Mutation → Async Notification

```mermaid
sequenceDiagram
    actor Client
    participant TaskController
    participant TaskService
    participant DB as PostgreSQL
    participant Publisher as ApplicationEventPublisher
    participant Listener as TaskNotificationEventListener
    participant NotifSvc as NotificationService
    participant WS as NotificationPublisher (STOMP)

    Client->>TaskController: PATCH /tasks/{id}/assign
    TaskController->>TaskService: assign(taskId, actorId, request)
    TaskService->>DB: load Task, verify assignee is team member
    TaskService->>DB: save(Task)
    TaskService->>Publisher: publishEvent(TaskAssignedEvent)
    TaskService-->>Client: 200 TaskResponse
    Note over Publisher,Listener: AFTER_COMMIT — original transaction has already committed
    Publisher-->>Listener: onTaskAssigned(event) [on notificationExecutor thread]
    Listener->>DB: re-fetch Task (own transaction, REQUIRES_NEW)
    Listener->>NotifSvc: createAndPush(recipientId, TASK_ASSIGNED, ...)
    NotifSvc->>DB: save(Notification)
    NotifSvc->>WS: pushToUser(recipientId, notification)
    WS-->>Client: STOMP frame on /user/queue/notifications (if connected)
```

## 5. Sequence: WebSocket Authentication

```mermaid
sequenceDiagram
    actor Browser
    participant WS as /ws (SockJS)
    participant Interceptor as StompAuthChannelInterceptor
    participant JwtProvider as JwtTokenProvider

    Browser->>WS: CONNECT (header: Authorization: Bearer <JWT>)
    WS->>Interceptor: preSend(CONNECT frame)
    Interceptor->>JwtProvider: isValid(token)?
    alt valid
        Interceptor->>JwtProvider: getUserId(token)
        Interceptor->>Interceptor: attach Principal to STOMP session
        WS-->>Browser: CONNECTED
        Browser->>WS: SUBSCRIBE /user/queue/notifications
    else invalid/missing
        WS-->>Browser: CONNECTED (unauthenticated — no user destination will resolve)
    end
```

## 6. Sequence: AI-Assisted Description

```mermaid
sequenceDiagram
    actor Client
    participant AiController
    participant AiSuggestionService
    participant Active as activeGenerator (Strategy)
    participant NoOp as NoOpContentGenerator
    participant Provider as External AI API

    Client->>AiController: POST /ai/suggest-description {title, hints}
    AiController->>AiSuggestionService: suggestDescription(request)
    AiSuggestionService->>Active: generateDescription(request) [on aiProviderExecutor]
    alt provider enabled and responds in time
        Active->>Provider: HTTP POST /chat/completions
        Provider-->>Active: generated text
        Active-->>AiSuggestionService: AiGenerationResult
    else timeout / error / disabled
        AiSuggestionService->>NoOp: generateDescription(request)
        NoOp-->>AiSuggestionService: templated AiGenerationResult
    end
    AiSuggestionService-->>Client: 200 {generatedText, providerName} — not persisted
```
