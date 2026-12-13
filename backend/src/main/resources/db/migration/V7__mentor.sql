-- Milestone 7: AI project mentor. Conversations belong to one idea; older turns are folded into a
-- rolling summary so the context sent to the model stays within budget.

CREATE TABLE mentor_conversations (
    id                 UUID          PRIMARY KEY,
    user_id            UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    idea_id            UUID          NOT NULL REFERENCES project_ideas (id) ON DELETE CASCADE,
    title              VARCHAR(120),
    summary            VARCHAR(8000),
    -- Messages with seq <= summarized_through are represented by the summary.
    summarized_through INT           NOT NULL DEFAULT 0,
    message_count      INT           NOT NULL DEFAULT 0,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX ix_mentor_conversations_idea ON mentor_conversations (user_id, idea_id, updated_at DESC);

CREATE TABLE mentor_messages (
    id              UUID          PRIMARY KEY,
    conversation_id UUID          NOT NULL REFERENCES mentor_conversations (id) ON DELETE CASCADE,
    seq             INT           NOT NULL,
    role            VARCHAR(10)   NOT NULL,
    content         VARCHAR(20000) NOT NULL,
    truncated       BOOLEAN       NOT NULL DEFAULT FALSE,
    -- The roadmap task the question was about (quick actions); kept as history if the task goes.
    task_id         UUID          REFERENCES roadmap_tasks (id) ON DELETE SET NULL,
    model           VARCHAR(60),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_mentor_messages_seq UNIQUE (conversation_id, seq),
    CONSTRAINT ck_mentor_messages_role CHECK (role IN ('USER', 'ASSISTANT'))
);
