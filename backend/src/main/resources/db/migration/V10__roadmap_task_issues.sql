-- Milestone 9: GitHub issues created by a roadmap export. Exporting again to the same repository
-- skips tasks that already have an issue there; another repository gets its own issues.

CREATE TABLE roadmap_task_issues (
    task_id      UUID          NOT NULL REFERENCES roadmap_tasks (id) ON DELETE CASCADE,
    repository   VARCHAR(140)  NOT NULL,
    issue_number INT           NOT NULL,
    issue_url    VARCHAR(500)  NOT NULL,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    PRIMARY KEY (task_id, repository),
    CONSTRAINT ck_roadmap_task_issues_repository CHECK (repository = lower(repository))
);
