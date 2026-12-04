-- Milestone 3: AI usage accounting, discovery requests (searches + generations) and project ideas.

CREATE TABLE ai_usage (
    id                 UUID          PRIMARY KEY,
    user_id            UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    operation          VARCHAR(40)   NOT NULL,
    provider           VARCHAR(20)   NOT NULL,
    model              VARCHAR(60)   NOT NULL,
    prompt_id          VARCHAR(60)   NOT NULL,
    prompt_version     INT           NOT NULL,
    input_tokens       INT           NOT NULL,
    output_tokens      INT           NOT NULL,
    estimated_cost_usd NUMERIC(12, 6) NOT NULL,
    latency_ms         BIGINT        NOT NULL,
    outcome            VARCHAR(20)   NOT NULL,
    reference_id       UUID,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_ai_usage_outcome CHECK (outcome IN
        ('SUCCESS', 'INVALID_OUTPUT', 'REFUSED', 'TRUNCATED', 'PROVIDER_ERROR'))
);

CREATE INDEX ix_ai_usage_user_created ON ai_usage (user_id, created_at);

-- One row per search, generation, surprise or refinement. Replaces the spec's separate
-- search_history and generation_history tables (see PLAN.md A8).
CREATE TABLE discovery_requests (
    id              UUID         PRIMARY KEY,
    user_id         UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    mode            VARCHAR(10)  NOT NULL,
    parent_id       UUID         REFERENCES discovery_requests (id) ON DELETE SET NULL,
    query_text      VARCHAR(1000),
    refinement_text VARCHAR(500),
    filters         JSONB,
    wizard_config   JSONB,
    interpretation  JSONB,
    assumptions     JSONB,
    status          VARCHAR(10)  NOT NULL,
    error_code      VARCHAR(40),
    prompt_id       VARCHAR(60),
    prompt_version  INT,
    model           VARCHAR(60),
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    completed_at    TIMESTAMPTZ,
    CONSTRAINT ck_discovery_mode CHECK (mode IN ('SEARCH', 'GENERATE', 'SURPRISE')),
    CONSTRAINT ck_discovery_status CHECK (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED'))
);

CREATE INDEX ix_discovery_requests_user_created ON discovery_requests (user_id, created_at DESC);
CREATE INDEX ix_discovery_requests_active ON discovery_requests (user_id, status)
    WHERE status IN ('PENDING', 'RUNNING');

CREATE TABLE project_ideas (
    id                     UUID         PRIMARY KEY,
    user_id                UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    discovery_request_id   UUID         REFERENCES discovery_requests (id) ON DELETE CASCADE,
    parent_idea_id         UUID         REFERENCES project_ideas (id) ON DELETE SET NULL,
    rank                   INT          NOT NULL,
    title                  VARCHAR(120) NOT NULL,
    summary                VARCHAR(500) NOT NULL,
    difficulty             VARCHAR(20)  NOT NULL,
    duration               VARCHAR(30)  NOT NULL,
    estimated_hours        INT          NOT NULL,
    project_type           VARCHAR(30)  NOT NULL,
    category               VARCHAR(80)  NOT NULL,
    complexity             VARCHAR(10)  NOT NULL,
    match_explanation      VARCHAR(1000) NOT NULL,
    details                JSONB        NOT NULL,
    details_schema_version INT          NOT NULL,
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_ideas_difficulty CHECK (difficulty IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT')),
    CONSTRAINT ck_ideas_duration CHECK (duration IN
        ('WEEKEND', 'ONE_TO_TWO_WEEKS', 'ONE_MONTH', 'TWO_TO_THREE_MONTHS', 'LONG_TERM')),
    CONSTRAINT ck_ideas_type CHECK (project_type IN ('REAL_WORLD_PRODUCT', 'SAAS', 'DEVELOPER_TOOL',
        'AUTOMATION_TOOL', 'AI_APPLICATION', 'ENTERPRISE_SYSTEM', 'DISTRIBUTED_SYSTEM', 'OPEN_SOURCE',
        'PERSONAL_PRODUCTIVITY')),
    CONSTRAINT ck_ideas_complexity CHECK (complexity IN ('SMALL', 'MEDIUM', 'LARGE'))
);

CREATE INDEX ix_project_ideas_user_created ON project_ideas (user_id, created_at DESC);
CREATE INDEX ix_project_ideas_request ON project_ideas (discovery_request_id);

CREATE TABLE project_features (
    idea_id     UUID          NOT NULL REFERENCES project_ideas (id) ON DELETE CASCADE,
    position    INT           NOT NULL,
    title       VARCHAR(120)  NOT NULL,
    description VARCHAR(1000) NOT NULL,
    is_mvp      BOOLEAN       NOT NULL,
    PRIMARY KEY (idea_id, position)
);

CREATE TABLE project_technologies (
    idea_id       UUID         NOT NULL REFERENCES project_ideas (id) ON DELETE CASCADE,
    technology_id UUID         NOT NULL REFERENCES technologies (id),
    role          VARCHAR(20)  NOT NULL,
    reason        VARCHAR(300) NOT NULL,
    PRIMARY KEY (idea_id, technology_id, role),
    CONSTRAINT ck_project_tech_role CHECK (role IN
        ('LANGUAGE', 'BACKEND', 'FRONTEND', 'DATABASE', 'INFRASTRUCTURE', 'AI', 'TESTING', 'OTHER'))
);

CREATE INDEX ix_project_technologies_technology ON project_technologies (technology_id);
