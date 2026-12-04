-- Milestone 4: saved projects (the library), discovery history filters and idea variants.

CREATE TABLE saved_projects (
    id                UUID           PRIMARY KEY,
    user_id           UUID           NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    idea_id           UUID           NOT NULL REFERENCES project_ideas (id) ON DELETE CASCADE,
    status            VARCHAR(20)    NOT NULL DEFAULT 'IDEA',
    favorite          BOOLEAN        NOT NULL DEFAULT FALSE,
    notes             VARCHAR(10000),
    version           BIGINT         NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    status_changed_at TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_saved_projects_user_idea UNIQUE (user_id, idea_id),
    CONSTRAINT ck_saved_projects_status CHECK (status IN
        ('IDEA', 'PLANNED', 'IN_PROGRESS', 'COMPLETED', 'ARCHIVED'))
);

CREATE INDEX ix_saved_projects_user_status ON saved_projects (user_id, status, updated_at DESC);
CREATE INDEX ix_saved_projects_user_favorite ON saved_projects (user_id, updated_at DESC) WHERE favorite;
CREATE INDEX ix_saved_projects_idea ON saved_projects (idea_id);

-- "Generate alternative versions" of an idea is a discovery request of mode VARIANT that points
-- at the idea it varies. Deleting that idea keeps the request (and its own ideas) in history.
ALTER TABLE discovery_requests
    ADD COLUMN parent_idea_id UUID REFERENCES project_ideas (id) ON DELETE SET NULL;

ALTER TABLE discovery_requests DROP CONSTRAINT ck_discovery_mode;
ALTER TABLE discovery_requests ADD CONSTRAINT ck_discovery_mode
    CHECK (mode IN ('SEARCH', 'GENERATE', 'SURPRISE', 'VARIANT'));

CREATE INDEX ix_discovery_requests_user_mode ON discovery_requests (user_id, mode, created_at DESC);
CREATE INDEX ix_discovery_requests_parent_idea ON discovery_requests (parent_idea_id);
CREATE INDEX ix_project_ideas_parent ON project_ideas (parent_idea_id);
