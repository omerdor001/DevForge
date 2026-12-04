-- Milestone 6: explorations (idea comparison, Architecture Challenge, Tech Stack Experimenter).

CREATE TABLE project_explorations (
    id             UUID         PRIMARY KEY,
    user_id        UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    kind           VARCHAR(30)  NOT NULL,
    status         VARCHAR(10)  NOT NULL,
    input          JSONB,
    content        JSONB,
    error_code     VARCHAR(40),
    prompt_id      VARCHAR(60),
    prompt_version INT,
    model          VARCHAR(60),
    version        BIGINT       NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    completed_at   TIMESTAMPTZ,
    CONSTRAINT ck_explorations_kind CHECK (kind IN ('COMPARISON', 'ARCHITECTURE_CHALLENGE', 'STACK_EXPERIMENT')),
    CONSTRAINT ck_explorations_status CHECK (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED'))
);

CREATE INDEX ix_explorations_user_created ON project_explorations (user_id, created_at DESC);
CREATE INDEX ix_explorations_active ON project_explorations (user_id, status)
    WHERE status IN ('PENDING', 'RUNNING');

-- The ideas an exploration is about (one for architecture and stack, two or three for a
-- comparison). Deleting an idea removes the link only; the exploration keeps a snapshot of it.
CREATE TABLE exploration_ideas (
    exploration_id UUID NOT NULL REFERENCES project_explorations (id) ON DELETE CASCADE,
    idea_id        UUID NOT NULL REFERENCES project_ideas (id) ON DELETE CASCADE,
    position       INT  NOT NULL,
    PRIMARY KEY (exploration_id, idea_id)
);

CREATE INDEX ix_exploration_ideas_idea ON exploration_ideas (idea_id);
