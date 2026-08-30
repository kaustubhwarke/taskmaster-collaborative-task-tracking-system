# TaskMaster: A Collaborative Task Tracking System

A production-grade backend for team-based task tracking and collaboration — secure auth, task
CRUD with filtering/sorting/full-text search, teams with role-based access, comments and file
attachments, real-time WebSocket notifications, and an AI-assisted task-description generator.

Built with **Java 21 + Spring Boot 3** and **PostgreSQL**. See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md),
[`docs/HLD.md`](docs/HLD.md), and [`docs/LLD.md`](docs/LLD.md) for the system design,
[`docs/UML.md`](docs/UML.md) for class/sequence/ER diagrams, and
[`docs/IMPLEMENTATION_PLAN.md`](docs/IMPLEMENTATION_PLAN.md) for how it was built in phases.

## Features

- **Auth**: JWT access + rotating refresh tokens, BCrypt password hashing, account lockout after
  repeated failed logins, rate-limited login/register endpoints.
- **Teams**: create/join teams, role-based access (Owner/Admin/Member), email-based invitations.
- **Tasks**: CRUD with optimistic locking, status/priority/assignee/due-date filtering, keyset
  (cursor) pagination, and full-text search over title/description.
- **Collaboration**: threaded comments and file attachments per task.
- **Real-time notifications**: STOMP over WebSocket (JWT-authenticated), with a persisted inbox
  as the durable fallback for offline users.
- **AI-assisted descriptions**: pluggable provider (`noop` by default, `openai` behind a config
  flag) that suggests a task description without auto-persisting it.
- **Enterprise concerns**: Caffeine caching, dedicated async executors, Micrometer metrics,
  structured logging with request correlation IDs, Flyway-managed schema with indexing tuned for
  the actual query patterns (see [`LLD.md`](LLD.md)).

## Tech Stack

| Concern | Choice |
|---|---|
| Language / framework | Java 21, Spring Boot 3.3 |
| Build | Maven |
| Database | PostgreSQL 16, Flyway migrations |
| Auth | JWT (JJWT), Spring Security |
| Caching | Caffeine (Spring Cache abstraction) |
| Real-time | Spring WebSocket (STOMP) |
| Docs | springdoc-openapi (Swagger UI) |
| Testing | JUnit 5, Mockito, Testcontainers, WireMock |
| Containerization | Docker, docker-compose |

## Running Locally

### With Docker Compose (recommended)

```bash
cp .env.example .env   # adjust secrets as needed
docker compose up --build
```

The API is then available at `http://localhost:8080/api/v1`, Swagger UI at
`http://localhost:8080/swagger-ui.html`, and health at `http://localhost:8080/actuator/health`.

### Without Docker

Requires a local PostgreSQL 16 instance and Java 21 + Maven.

```bash
createdb taskmaster
export DB_URL=jdbc:postgresql://localhost:5432/taskmaster
export DB_USERNAME=taskmaster
export DB_PASSWORD=taskmaster
mvn spring-boot:run
```

## Running Tests

```bash
mvn verify
```

Integration tests spin up a real PostgreSQL container via Testcontainers (requires Docker to be
running) so Flyway migrations, full-text search, and JSON columns are exercised for real rather
than against an in-memory substitute. 240 tests, **100% JaCoCo line coverage enforced by the
build** — see [`docs/IMPLEMENTATION_PLAN.md`](docs/IMPLEMENTATION_PLAN.md) ("Test Coverage") for
exactly what that does and doesn't mean, and the real bugs closing the gap surfaced.

## API Overview

All endpoints are under `/api/v1`. Full request/response contracts are in the OpenAPI docs
(`/v3/api-docs`, or Swagger UI) once the app is running, and summarized in [`LLD.md`](LLD.md).

| Resource | Base path |
|---|---|
| Auth | `/api/v1/auth` |
| Users | `/api/v1/users` |
| Teams | `/api/v1/teams` |
| Invitations | `/api/v1/invitations` |
| Tasks | `/api/v1/teams/{teamId}/tasks`, `/api/v1/tasks` |
| Comments | `/api/v1/tasks/{taskId}/comments`, `/api/v1/comments` |
| Attachments | `/api/v1/tasks/{taskId}/attachments`, `/api/v1/attachments` |
| Notifications | `/api/v1/notifications` |
| AI | `/api/v1/ai` |
| WebSocket | `/ws` (STOMP) |

## Project Structure

See [`docs/PROJECT_STRUCTURE.md`](docs/PROJECT_STRUCTURE.md) for the full package/file layout.

## Documentation Index

All design documentation lives under [`docs/`](docs/):

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — system overview, technology choices, cross-cutting concerns
- [`docs/HLD.md`](docs/HLD.md) — high-level design: modules, major flows, deployment topology
- [`docs/LLD.md`](docs/LLD.md) — low-level design: schema, indexes, API contract, security/caching detail
- [`docs/UML.md`](docs/UML.md) — class diagram, ER diagram, and sequence diagrams for the major flows
- [`docs/IMPLEMENTATION_PLAN.md`](docs/IMPLEMENTATION_PLAN.md) — phased build plan and scope decisions
- [`docs/PROJECT_STRUCTURE.md`](docs/PROJECT_STRUCTURE.md) — package/file hierarchy

---

## Appendix: Original Assignment Brief

The sections below are the original assignment brief this project was built against, preserved
for reference.

### Brief

Develop a backend system for a task tracking and management application that facilitates
collaboration and organization within teams or projects. The application should allow users to
create, assign, and track tasks, as well as collaborate with team members through comments and
attachments.

### Detailed Requirements

**Project Setup**

- *Node.js*: Set up a Node.js project using Express.js; initialize dependencies with npm or yarn;
  use a chosen database system for data storage.
- *Java*: Set up a Java project using a framework such as Spring Boot; use Maven or Gradle for
  dependency management; choose a database system for data storage (e.g., MySQL, PostgreSQL,
  MongoDB). **(This is the path this repository implements.)**

**User Authentication and Management**

- Implement secure user authentication and authorization.
- Provide endpoints for user registration, login, and profile management.
- Use secure password hashing and consider implementing JWT for session management.

**Task Management**

- Design a data model for tasks with attributes like title, description, and due date.
- Implement CRUD operations for tasks.
- Include features for task filtering, sorting, and searching.

**Team/Project Collaboration**

- Allow users to create or join teams/projects.
- Enable task assignment within teams/projects.
- Implement comments and attachments feature for tasks.
- *(Optional Extension)* Implement real-time updates and notifications.

**RESTful API Endpoints**

- Design endpoints for user authentication, task management, and collaboration features.
- Ensure proper validation and error handling.
- Follow RESTful API best practices.

### User Stories

- As a user, I want to be able to create a new account so that I can access the task tracking platform.
- As a user, I want to log in to my account securely using my credentials.
- As a user, I want to view my profile and update my personal information.
- As a user, I want to create a new task with a title, description, and due date.
- As a user, I want to view a list of all tasks assigned to me.
- As a user, I want to mark a task as completed when I finish working on it.
- As a user, I want to assign a task to another team member.
- As a user, I want to filter tasks based on their status (e.g., open, completed).
- As a user, I want to search for tasks by title or description.
- As a user, I want to collaborate with team members by adding comments and attachments to tasks.
- As a user, I want to create a new team or project and invite team members to join.
- As a user, I want to securely log out of my account when I'm done using the platform.
- *(Optional Extension)* As a user, I want to receive notifications when a task is assigned to me
  or updated. (Implement real-time notifications using WebSockets or Server-Sent Events)
- *(Optional but good to have)* As a user, I want to integrate a generative AI model to
  automatically generate task descriptions or summaries based on user input, reducing manual
  effort in task creation.

### Submission Guidelines

- Write a clear and concise README file.
- To submit your project, please provide a link to your GitHub repository.

**Code Quality**

- Follow best practices for code organization and styling.
- Include comments and documentation where necessary.
- Ensure your code is clean and maintainable.

> **Important:** Make sure the repository is public.
