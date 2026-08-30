# Architecture

## Overview

TaskMaster is a single deployable Spring Boot application backed by PostgreSQL. It is
package-by-feature (not layer-by-layer at the top level) — each business capability (`user`,
`team`, `task`, `comment`, `attachment`, `notification`, `ai`) owns its own
controller/service/repository/dto/domain/mapper slice, with shared infrastructure in `common`,
`security`, and `event`. See [`PROJECT_STRUCTURE.md`](PROJECT_STRUCTURE.md) for the full tree.

```
                        ┌─────────────────────────┐
                        │        Clients          │
                        │  (REST + STOMP/WebSocket)│
                        └────────────┬────────────┘
                                     │
                        ┌────────────▼────────────┐
                        │   Spring MVC Controllers │
                        │  (validation, mapping)   │
                        └────────────┬────────────┘
                                     │
              ┌──────────────────────┼──────────────────────┐
              ▼                      ▼                      ▼
      ┌───────────────┐     ┌───────────────┐      ┌────────────────┐
      │ Auth/Security  │     │ Domain Services│      │  AI Strategy    │
      │ JWT, RBAC,     │     │ user/team/task/│      │  (noop/openai)  │
      │ rate limiting  │     │ comment/attach │      └────────────────┘
      └───────────────┘     └──────┬────────┘
                                     │ publishes domain events
                                     ▼
                        ┌─────────────────────────┐
                        │  ApplicationEventPublisher│
                        └────────────┬────────────┘
                                     │ @TransactionalEventListener(AFTER_COMMIT)
                                     ▼
                        ┌─────────────────────────┐
                        │   Notification Service   │──▶ Notification table (durable)
                        │  (dedicated async pool)   │──▶ STOMP push (best-effort)
                        └─────────────────────────┘

      ┌───────────────┐     ┌───────────────┐      ┌────────────────┐
      │  Caffeine Cache│     │  PostgreSQL    │      │ Local/S3-ready  │
      │  (membership,  │◀───▶│  (Flyway-      │      │ file storage    │
      │  profiles, ...)│     │  migrated)     │      │ abstraction     │
      └───────────────┘     └───────────────┘      └────────────────┘
```

## Technology Choices and Rationale

| Decision | Why |
|---|---|
| Java 21 + Spring Boot 3 | Mature DI/AOP support needed for declarative team-role authorization, `@Async`/`@Scheduled`, and Spring Data JPA's Specification API for dynamic task filtering. |
| PostgreSQL | Relational integrity for the User↔Team↔Task graph, plus native `tsvector`/GIN full-text search and `jsonb` for notification payloads — no extra search/document store needed. |
| Flyway | Plain versioned SQL gives full control over Postgres-specific DDL (generated columns, GIN indexes) that an ORM-driven schema generator wouldn't produce correctly. |
| Caffeine (not Redis) | Single-instance deployment target; Caffeine avoids an external cache dependency. Documented scale-out trigger: move to Redis only if/when the app runs on more than one instance (see below). |
| JWT access + opaque rotating refresh tokens | Stateless access tokens scale without a session store; refresh tokens are hashed at rest and rotated on every use so theft is detectable (reuse of a revoked token revokes the whole chain). |
| STOMP over WebSocket (Spring's simple broker) | Matches the JWT auth model (CONNECT-time header), and the in-memory broker is sufficient for a single instance. |
| MapStruct + Lombok | Keeps entities off the wire (DTO mapping) and eliminates boilerplate getters/builders without runtime reflection cost. |

## Cross-Cutting Concerns (summary — see LLD.md for detail)

- **Multithreading**: domain mutations publish events; dedicated `ThreadPoolTaskExecutor` beans
  (`notificationExecutor`, `aiProviderExecutor`, `attachmentExecutor`) handle side effects off the
  request thread. Events carry IDs only, never entities, across thread boundaries.
- **Caching**: `teamMembership` (authorization hot path), `userProfiles`, `teamDetails`, and a
  short-TTL `taskById` are cached; task lists/search/notifications are never cached.
  Invalidation is synchronous, driven by the same domain events.
- **Security**: JWT + BCrypt + rate limiting + account lockout + centralized `ProblemDetail`
  error responses + CORS allowlist.
- **Observability**: two complementary layers — an app-level correlation ID (`X-Correlation-Id`,
  propagated into async threads via `MdcTaskDecorator`, meant for support/ticket tracing across
  systems) **and** proper distributed tracing (Micrometer Tracing + Brave, `traceId`/`spanId`
  auto-populated into MDC and log lines, exportable to Zipkin/any OTLP-compatible backend via
  `management.zipkin.tracing.endpoint`). Sampling defaults to 100% (`management.tracing.sampling.probability`,
  tune down in high-throughput production). Plus Actuator health/metrics and Micrometer executor
  metrics.

## Scale-Out Path (not yet needed, but designed for)

The two things that assume a single instance today are the Caffeine caches (instance-local) and
the WebSocket simple broker (no cross-instance relay). If TaskMaster is ever deployed across
multiple instances:

1. Swap `CacheConfig`'s `CaffeineCacheManager` for a Redis-backed `CacheManager`
   (`spring.cache.type=redis`) — the `@Cacheable`/`@CacheEvict` call sites don't change.
2. Swap the WebSocket simple broker for a relay-capable broker (RabbitMQ STOMP plugin or Redis
   pub/sub) in `WebSocketConfig#configureMessageBroker`.
3. The attachment `StorageService` interface already isolates local-disk storage behind an
   abstraction — swap in an S3/GCS-backed implementation without touching `AttachmentService`.

No other part of the system assumes single-instance affinity (auth is stateless JWT; the
scheduler is idempotent via the notification-dedup check).
