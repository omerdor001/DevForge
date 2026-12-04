-- Milestone 5: AI roadmaps. A roadmap is versioned per idea; exactly one successful version is current.

CREATE TABLE project_roadmaps (
    id              UUID          PRIMARY KEY,
    idea_id         UUID          NOT NULL REFERENCES project_ideas (id) ON DELETE CASCADE,
    user_id         UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    version_no      INT           NOT NULL,
    is_current      BOOLEAN       NOT NULL DEFAULT FALSE,
    status          VARCHAR(10)   NOT NULL,
    timeframe       VARCHAR(30)   NOT NULL,
    hours_per_week  INT           NOT NULL,
    refinement_text VARCHAR(500),
    summary         VARCHAR(2000),
    assumptions     JSONB,
    error_code      VARCHAR(40),
    prompt_id       VARCHAR(60),
    prompt_version  INT,
    model           VARCHAR(60),
    version         BIGINT        NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    completed_at    TIMESTAMPTZ,
    CONSTRAINT uq_roadmaps_idea_version UNIQUE (idea_id, version_no),
    CONSTRAINT ck_roadmaps_status CHECK (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT ck_roadmaps_timeframe CHECK (timeframe IN
        ('WEEKEND', 'ONE_TO_TWO_WEEKS', 'ONE_MONTH', 'TWO_TO_THREE_MONTHS', 'LONG_TERM')),
    CONSTRAINT ck_roadmaps_hours CHECK (hours_per_week BETWEEN 1 AND 80),
    CONSTRAINT ck_roadmaps_current_succeeded CHECK (NOT is_current OR status = 'SUCCEEDED')
);

CREATE UNIQUE INDEX uq_roadmaps_current ON project_roadmaps (idea_id) WHERE is_current;
CREATE INDEX ix_roadmaps_user_status ON project_roadmaps (user_id, status);

CREATE TABLE roadmap_phases (
    id         UUID          PRIMARY KEY,
    roadmap_id UUID          NOT NULL REFERENCES project_roadmaps (id) ON DELETE CASCADE,
    phase      VARCHAR(20)   NOT NULL,
    position   INT           NOT NULL,
    summary    VARCHAR(1000) NOT NULL,
    CONSTRAINT uq_phases_roadmap_phase UNIQUE (roadmap_id, phase),
    CONSTRAINT ck_phases_phase CHECK (phase IN ('PLANNING', 'DESIGN', 'DEVELOPMENT', 'TESTING', 'DEPLOYMENT'))
);

CREATE TABLE roadmap_tasks (
    id                  UUID          PRIMARY KEY,
    roadmap_id          UUID          NOT NULL REFERENCES project_roadmaps (id) ON DELETE CASCADE,
    phase_id            UUID          NOT NULL REFERENCES roadmap_phases (id) ON DELETE CASCADE,
    title               VARCHAR(160)  NOT NULL,
    description         VARCHAR(2000) NOT NULL DEFAULT '',
    effort_hours        INT           NOT NULL,
    priority            VARCHAR(10)   NOT NULL,
    status              VARCHAR(12)   NOT NULL DEFAULT 'TODO',
    scope               VARCHAR(10)   NOT NULL,
    acceptance_criteria JSONB         NOT NULL DEFAULT '[]',
    position            INT           NOT NULL,
    is_custom           BOOLEAN       NOT NULL DEFAULT FALSE,
    completed_at        TIMESTAMPTZ,
    version             BIGINT        NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_tasks_effort CHECK (effort_hours BETWEEN 0 AND 200),
    CONSTRAINT ck_tasks_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT ck_tasks_status CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE', 'SKIPPED')),
    CONSTRAINT ck_tasks_scope CHECK (scope IN ('MVP', 'OPTIONAL'))
);

CREATE INDEX ix_tasks_phase_position ON roadmap_tasks (phase_id, position);
CREATE INDEX ix_tasks_roadmap ON roadmap_tasks (roadmap_id);

CREATE TABLE task_dependencies (
    task_id            UUID NOT NULL REFERENCES roadmap_tasks (id) ON DELETE CASCADE,
    depends_on_task_id UUID NOT NULL REFERENCES roadmap_tasks (id) ON DELETE CASCADE,
    PRIMARY KEY (task_id, depends_on_task_id),
    CONSTRAINT ck_task_dependency_not_self CHECK (task_id <> depends_on_task_id)
);

CREATE INDEX ix_task_dependencies_depends_on ON task_dependencies (depends_on_task_id);
