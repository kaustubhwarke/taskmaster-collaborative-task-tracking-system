-- Core schema for TaskMaster. UUID primary keys are assigned application-side (Hibernate
-- GenerationType.UUID) so no DB-side default/extension is required for id generation.

CREATE TABLE users (
    id                  UUID PRIMARY KEY,
    email               VARCHAR(255) NOT NULL,
    password_hash       VARCHAR(255) NOT NULL,
    full_name           VARCHAR(150) NOT NULL,
    avatar_url          VARCHAR(500),
    status              VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    global_role         VARCHAR(20)  NOT NULL DEFAULT 'USER',
    failed_login_attempts INTEGER   NOT NULL DEFAULT 0,
    locked_until        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX idx_users_email_lower ON users (lower(email));

CREATE TABLE teams (
    id                  UUID PRIMARY KEY,
    name                VARCHAR(150) NOT NULL,
    slug                VARCHAR(160) NOT NULL,
    description         TEXT,
    created_by          UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX idx_teams_slug ON teams (slug);
CREATE INDEX idx_teams_created_by ON teams (created_by);

CREATE TABLE team_members (
    id                  UUID PRIMARY KEY,
    team_id             UUID NOT NULL REFERENCES teams(id) ON DELETE CASCADE,
    user_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role                VARCHAR(20) NOT NULL,
    joined_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX idx_team_members_team_user ON team_members (team_id, user_id);
CREATE INDEX idx_team_members_user ON team_members (user_id);

CREATE TABLE team_invitations (
    id                  UUID PRIMARY KEY,
    team_id             UUID NOT NULL REFERENCES teams(id) ON DELETE CASCADE,
    invited_email       VARCHAR(255) NOT NULL,
    invited_by          UUID NOT NULL REFERENCES users(id),
    token               VARCHAR(64) NOT NULL,
    role                VARCHAR(20) NOT NULL DEFAULT 'MEMBER',
    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    expires_at          TIMESTAMPTZ NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX idx_team_invitations_token ON team_invitations (token);
CREATE INDEX idx_team_invitations_team ON team_invitations (team_id);
CREATE INDEX idx_team_invitations_email ON team_invitations (invited_email);

CREATE TABLE tasks (
    id                  UUID PRIMARY KEY,
    team_id             UUID NOT NULL REFERENCES teams(id) ON DELETE CASCADE,
    title               VARCHAR(255) NOT NULL,
    description         TEXT,
    status              VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    priority            VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    due_date            TIMESTAMPTZ,
    assignee_id         UUID REFERENCES users(id),
    creator_id          UUID NOT NULL REFERENCES users(id),
    ai_generated_description BOOLEAN NOT NULL DEFAULT false,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_tasks_team ON tasks (team_id);
CREATE INDEX idx_tasks_assignee ON tasks (assignee_id);
CREATE INDEX idx_tasks_creator ON tasks (creator_id);
CREATE INDEX idx_tasks_team_status_due_date ON tasks (team_id, status, due_date);
CREATE INDEX idx_tasks_assignee_status ON tasks (assignee_id, status);
CREATE INDEX idx_tasks_due_date ON tasks (due_date);
CREATE INDEX idx_tasks_created_at ON tasks (created_at);

CREATE TABLE comments (
    id                  UUID PRIMARY KEY,
    task_id             UUID NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    author_id           UUID NOT NULL REFERENCES users(id),
    body                TEXT NOT NULL,
    edited              BOOLEAN NOT NULL DEFAULT false,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_comments_task_created ON comments (task_id, created_at);
CREATE INDEX idx_comments_author ON comments (author_id);

CREATE TABLE attachments (
    id                  UUID PRIMARY KEY,
    task_id             UUID NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    uploaded_by         UUID NOT NULL REFERENCES users(id),
    file_name           VARCHAR(255) NOT NULL,
    content_type        VARCHAR(100) NOT NULL,
    size_bytes          BIGINT NOT NULL,
    storage_key         VARCHAR(500) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_attachments_task ON attachments (task_id);
CREATE INDEX idx_attachments_uploaded_by ON attachments (uploaded_by);

CREATE TABLE notifications (
    id                  UUID PRIMARY KEY,
    recipient_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type                VARCHAR(40) NOT NULL,
    related_entity_type VARCHAR(40),
    related_entity_id   UUID,
    payload             JSONB,
    is_read             BOOLEAN NOT NULL DEFAULT false,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_notifications_recipient_read_created ON notifications (recipient_id, is_read, created_at DESC);

CREATE TABLE refresh_tokens (
    id                  UUID PRIMARY KEY,
    user_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash          VARCHAR(255) NOT NULL,
    expires_at          TIMESTAMPTZ NOT NULL,
    revoked             BOOLEAN NOT NULL DEFAULT false,
    replaced_by_id       UUID,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX idx_refresh_tokens_hash ON refresh_tokens (token_hash);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);

CREATE TABLE audit_log (
    id                  UUID PRIMARY KEY,
    actor_id            UUID REFERENCES users(id),
    entity_type         VARCHAR(40) NOT NULL,
    entity_id           UUID NOT NULL,
    action              VARCHAR(20) NOT NULL,
    diff                JSONB,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_log_entity ON audit_log (entity_type, entity_id);
CREATE INDEX idx_audit_log_actor ON audit_log (actor_id);
CREATE INDEX idx_audit_log_created_at ON audit_log (created_at);
