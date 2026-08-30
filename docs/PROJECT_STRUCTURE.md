# Project Structure

Package-by-feature: each business capability owns its own `controller` / `service` / `repository`
/ `dto` / `domain` / `mapper` slice. Shared infrastructure lives in `common`, `security`, and
`event`. Root package: `com.taskmaster`.

```
taskmaster-collaborative-task-tracking-system/
├── pom.xml                          Maven build: Spring Boot 3.3 BOM, all dependencies, JaCoCo/Checkstyle/SpotBugs/OWASP plugins
├── Dockerfile                       Multi-stage build (Maven build stage → slim JRE runtime, non-root user)
├── docker-compose.yml                app + postgres, named volumes for DB data and attachments
├── .env.example                     Template for local docker-compose secrets
├── .gitignore
├── lombok.config                     Enables @lombok.Generated tagging so JaCoCo's built-in filter excludes Lombok boilerplate from coverage
├── README.md                         Project overview, setup/run instructions, API index (+ original assignment brief as an appendix)
├── docs/
│   ├── ARCHITECTURE.md                System overview, tech choices, cross-cutting concerns, scale-out path
│   ├── HLD.md                         Bounded modules, major flows, deployment view
│   ├── LLD.md                         Schema/indexes, keyset pagination, security/caching/async detail, API contract table
│   ├── UML.md                         Class diagram, ER diagram, and sequence diagrams for the major flows
│   ├── IMPLEMENTATION_PLAN.md         Phased build log, scope decisions, user-story coverage, verification steps
│   └── PROJECT_STRUCTURE.md           This file
├── .github/workflows/ci.yml          Build, test (incl. Testcontainers), Checkstyle, SpotBugs, OWASP dependency-check
│
└── src/
    ├── main/
    │   ├── resources/
    │   │   ├── application.yml               Base config: datasource, JPA, Flyway, cache, Actuator, taskmaster.* namespace
    │   │   ├── application-local.yml          Dev overrides (verbose SQL logging)
    │   │   ├── application-docker.yml         docker-compose datasource override
    │   │   ├── application-prod.yml           Production overrides (quieter logging, stricter health exposure)
    │   │   ├── logback-spring.xml             Console pattern locally, JSON (Logstash encoder) in prod/docker
    │   │   └── db/migration/
    │   │       ├── V1__init_schema.sql        All tables, FKs, base indexes
    │   │       └── V2__search_indexes.sql     Generated tsvector column + GIN index for full-text search
    │   │
    │   └── java/com/taskmaster/
    │       ├── TaskMasterApplication.java     Boot entrypoint; enables caching/async/scheduling/JPA auditing
    │       │
    │       ├── common/                        Cross-cutting infrastructure, no business logic
    │       │   ├── domain/BaseEntity.java              UUID id + audit timestamps + @Version, shared by every entity
    │       │   ├── config/SecurityConfig.java          Filter chain, CORS, method security, password encoder
    │       │   ├── config/AsyncConfig.java             Named ThreadPoolTaskExecutor beans + Micrometer binding
    │       │   ├── config/CacheConfig.java             Caffeine CacheManager, per-cache TTL/size
    │       │   ├── config/MdcTaskDecorator.java        Propagates correlation id onto async worker threads
    │       │   ├── config/CorsProperties.java          Bound from taskmaster.cors.*
    │       │   ├── config/OpenApiConfig.java           Swagger UI bearer-auth scheme
    │       │   ├── cache/CacheInvalidationListener.java Synchronous cache eviction on domain events
    │       │   ├── exception/                          TaskMasterException hierarchy + GlobalExceptionHandler (RFC 7807)
    │       │   ├── util/SlugUtils.java                 Team slug generation
    │       │   └── web/                                CorrelationIdFilter, PageResponse, CursorUtils, CursorPageResponse
    │       │
    │       ├── security/                       Auth/authorization infrastructure shared across features
    │       │   ├── JwtTokenProvider.java, JwtProperties.java     Access-token issuing/validation
    │       │   ├── JwtAuthenticationFilter.java, UserPrincipal.java, CustomUserDetailsService.java
    │       │   ├── TeamSecurity.java                    Cached team-role lookups, used by @PreAuthorize and the aspect below
    │       │   ├── RequireTeamRole.java, TeamRoleAuthorizationAspect.java   Declarative team-role enforcement (AOP)
    │       │   └── ratelimit/RateLimitProperties.java, RateLimitingFilter.java   bucket4j rate limiting on auth endpoints
    │       │
    │       ├── event/                          Domain event records (IDs only — safe across thread boundaries)
    │       │   Task{Created,Assigned,StatusChanged,Updated}Event, CommentAddedEvent,
    │       │   AttachmentUploadedEvent, Team{MembershipChanged,Updated}Event
    │       │
    │       ├── auth/                           Registration, login, token refresh/rotation, logout
    │       │   ├── domain/RefreshToken.java, repository/RefreshTokenRepository.java
    │       │   ├── service/AuthService.java, service/TokenHasher.java
    │       │   ├── controller/AuthController.java
    │       │   └── dto/                        Register/Login/Refresh/ChangePassword requests, TokenResponse
    │       │
    │       ├── user/                           Profile read/update
    │       │   domain/{User,UserStatus,GlobalRole}.java, repository/UserRepository.java,
    │       │   service/UserService.java, controller/UserController.java, dto/, mapper/UserMapper.java
    │       │
    │       ├── team/                           Teams, memberships, roles, invitations
    │       │   ├── domain/{Team,TeamMembership,TeamRole,TeamInvitation,InvitationStatus}.java
    │       │   ├── repository/{Team,TeamMembership,TeamInvitation}Repository.java
    │       │   ├── service/TeamService.java
    │       │   ├── controller/{Team,Invitation}Controller.java
    │       │   ├── dto/                        Create/Update team, member role, invitation DTOs
    │       │   └── mapper/TeamMapper.java
    │       │
    │       ├── task/                           Task CRUD, filtering/sorting/search, lifecycle
    │       │   ├── domain/{Task,TaskStatus,TaskPriority}.java          changeStatus() guards terminal-state transitions
    │       │   ├── repository/TaskRepository.java, TaskSpecification.java, TaskSortField.java
    │       │   ├── service/TaskService.java                            keyset pagination, optimistic locking, authorization
    │       │   ├── controller/TaskController.java
    │       │   ├── dto/                        Create/Update task, status, assign, list-query, response
    │       │   └── mapper/TaskMapper.java
    │       │
    │       ├── comment/                        Threaded comments on tasks
    │       │   domain/Comment.java, repository/CommentRepository.java, service/CommentService.java,
    │       │   controller/CommentController.java, dto/, mapper/CommentMapper.java
    │       │
    │       ├── attachment/                     File upload/download/delete
    │       │   ├── domain/Attachment.java, repository/AttachmentRepository.java
    │       │   ├── service/AttachmentService.java
    │       │   ├── storage/StorageService.java (interface), LocalDiskStorageService.java, StorageProperties.java
    │       │   ├── controller/AttachmentController.java
    │       │   ├── dto/AttachmentResponse.java, mapper/AttachmentMapper.java
    │       │
    │       ├── notification/                   Persisted inbox + real-time push + due-soon reminders
    │       │   ├── domain/{Notification,NotificationType}.java
    │       │   ├── repository/NotificationRepository.java
    │       │   ├── service/NotificationService.java
    │       │   ├── listener/TaskNotificationEventListener.java     @TransactionalEventListener(AFTER_COMMIT), @Async
    │       │   ├── websocket/WebSocketConfig.java, StompAuthChannelInterceptor.java, NotificationPublisher.java
    │       │   ├── scheduler/DueSoonReminderScheduler.java, NotificationSchedulerProperties.java
    │       │   ├── controller/NotificationController.java
    │       │   ├── dto/NotificationResponse.java, mapper/NotificationMapper.java
    │       │
    │       └── ai/                             Pluggable AI-assisted task-description generation
    │           ├── AiContentGenerator.java (Strategy interface), AiConfig.java (provider selection)
    │           ├── provider/NoOpContentGenerator.java, provider/OpenAiContentGenerator.java
    │           ├── AiSuggestionService.java, AiProperties.java, AiHealthIndicator.java
    │           ├── AiController.java
    │           └── dto/{AiGenerationRequest,AiGenerationResult,AiStatusResponse}.java
    │
    └── test/                                240 tests total; 100% JaCoCo line coverage (see docs/IMPLEMENTATION_PLAN.md "Test Coverage")
        ├── resources/application-test.yml       Test profile: noop AI, test JWT secret, high rate limits, small max-upload-size
        └── java/com/taskmaster/
            ├── AbstractIntegrationTest.java     Singleton-pattern Testcontainers PostgreSQL base class for full-stack tests
            ├── integration/                     One *FlowIntegrationTest per resource (Auth, User, Team, Task,
            │                                     Comment, Attachment, Notification, Ai) plus the original
            │                                     TaskCollaborationFlowIntegrationTest golden path — full HTTP surface
            │                                     including authorization-denied/not-found/conflict paths, real
            │                                     Postgres + Flyway + async notification delivery
            ├── auth/, security/, task/, team/, comment/, attachment/,
            │   notification/, ai/, common/       Unit tests (Mockito) mirroring the main source tree — one test
            │                                     class per service/filter/listener/aspect/scheduler/utility,
            │                                     covering branches the integration suite can't reach deterministically
            │                                     (e.g. TaskServiceTest's genuine concurrent-optimistic-lock race,
            │                                     RateLimitingFilterTest's 429 threshold, TokenHasherTest's
            │                                     unreachable-in-practice NoSuchAlgorithmException via static mocking)
            └── ai/provider/OpenAiContentGeneratorTest.java   WireMock contract test for the OpenAI adapter
```
