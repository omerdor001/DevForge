-- Milestone 8 EXPLAIN review (docs/performance/explain-review.md): foreign keys whose parent rows
-- get deleted need an index on the referencing column, or every delete scans the child table.
-- Measured on 5,000 users (scripts/perf), these three were the only slow paths.

-- Deleting a roadmap task sets mentor_messages.task_id to NULL. Without this, deleting the power
-- user's account spent 31 s of 39 s here. Most messages have no task, so the index is partial;
-- the FK check (task_id = $1) still uses it.
CREATE INDEX ix_mentor_messages_task ON mentor_messages (task_id) WHERE task_id IS NOT NULL;

-- Deleting a history entry sets its refinements' parent_id to NULL. The housekeeping purge of
-- empty history entries spent 272 s here.
CREATE INDEX ix_discovery_requests_parent ON discovery_requests (parent_id) WHERE parent_id IS NOT NULL;

-- Deleting an idea cascades to its conversations. ix_mentor_conversations_idea leads with
-- user_id, so it cannot serve the lookup by idea_id alone; the housekeeping purge of unsaved
-- ideas spent 126 s of 195 s here, and its NOT EXISTS check needs the same index.
CREATE INDEX ix_mentor_conversations_idea_id ON mentor_conversations (idea_id);
