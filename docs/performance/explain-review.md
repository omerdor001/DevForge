# EXPLAIN review (Milestone 8)

Every query shape the API and background jobs run was executed with `EXPLAIN (ANALYZE, BUFFERS)`
against synthetic data on PostgreSQL 16. Result: all user-facing reads already use indexes and
finish in under 3 ms when the cache is warm. The slow paths were deletes: three foreign keys had no
index on the referencing column, so every delete of a parent row scanned the child table.
Migration `V9__foreign_key_indexes.sql` adds those indexes, and the housekeeping purges now delete
in batches.

## How to reproduce

```bash
scripts/perf/run.sh            # throwaway postgres:16 container, migrations, seed, EXPLAIN (~1 min)
python scripts/perf/summarize.py   # per query: execution time, sequential scans, slow FK triggers
```

`run.sh --keep` leaves the `devforge-perf` container running for ad-hoc queries. Plans are written to
`scripts/perf/out/` (not committed). The queries are in `scripts/perf/explain.sql`; each one names
the repository method it mirrors.

## Data

`scripts/perf/seed.sql`: 5,000 users, each with 15 discovery requests, 60 ideas (3 features and 3
technologies each), 5 saved ideas, a roadmap for 60% of them (5 phases, 10 tasks) and a mentor
conversation of 20 messages for 30%. One power user has about 40 times that (600 requests, 2,400
ideas, 200 saved), so per-user queries are measured at the tail too. In total about 300k ideas,
900k features, 900k technology links, 150k tasks and 150k mentor messages.

Per-user queries only touch one user's rows through `(user_id, …)` indexes, so their cost depends
on the size of the largest account, not on the number of users. The deletes and housekeeping
statements scale with whole tables; their findings get worse with more data, never better.

## Results

Times are execution times in milliseconds for the power user, before and after V9 (same data).

### Reads: no changes needed

| Query | Before | After | Plan |
|---|---:|---:|---|
| Login by email, sessions by principal | 0.1 | 0.1 | unique / principal index |
| Discovery history page and count, by mode | 1.0 | 0.6 | `ix_discovery_requests_user_created`, `_user_mode` |
| Idea titles for a history page | 2.9 | 2.3 | `ix_project_ideas_request` |
| Active-job count, daily token budget (every AI call) | 0.6 | 0.3 | partial `_active` indexes, `ix_ai_usage_user_created` |
| Recent ideas (dashboard) | 0.2 | 0.3 | `ix_project_ideas_user_created` |
| Library: default, status, favorites, sort by created or title, text search, technology | 0.3–6.2 | 0.2–2.3 | user's saved rows by index, top-N sort in memory |
| Library roadmap progress (20 cards) | 1.8 | 0.7 | `uq_roadmaps_current`, `ix_tasks_roadmap` |
| Current roadmap and its tasks | 0.3 | 0.2 | `uq_roadmaps_current`, `ix_tasks_roadmap` |
| Mentor conversations, newest message page | 0.4 | 0.2 | `ix_mentor_conversations_idea`, `uq_mentor_messages_seq` |
| Explorations of an idea | 1.0 | 0.3 | `ix_exploration_ideas_idea` |
| Startup: fail interrupted jobs | 0.6 | 0.8 | partial `_active` indexes |

The first library query read 70 ms before and 25 ms after; both are a cold cache (about 230 pages
read from disk on first touch), and the plan itself is index-only. Library filters sort a user's
saved rows in memory; that stays cheap because a library holds hundreds of rows, not millions.

### Deletes: three missing foreign-key indexes

| Operation | Before | After | Cause |
|---|---:|---:|---|
| Delete a roadmap task | 69 ms | 2 ms | `mentor_messages.task_id` (ON DELETE SET NULL) scanned 150k messages |
| Delete a history entry | 409 ms | 5 ms | `discovery_requests.parent_id` and `mentor_messages.task_id` |
| Delete a typical account | 974 ms | 24 ms | the same, once per request and task |
| Delete the power user's account | 38.8 s | 1.0 s | 31.5 s in the `task_id` checks alone |
| Housekeeping: purge empty history (90-day cutoff) | 278 s | 2.7 s | `discovery_requests.parent_id` |
| Housekeeping: purge unsaved ideas (90-day cutoff, 208k ideas) | 195 s | 49 s | `mentor_conversations.idea_id` (the existing index leads with `user_id`) |

The 49 s that remain are the ordinary cost of checking 208k deleted ideas against eight child
tables, all indexed. It only happens on the first run after a retention is configured; later runs
delete one day's worth. The purges now delete 1,000 rows per statement, each committed on its own
(`HousekeepingService.BATCH_SIZE`), so that first run never holds one long transaction or its locks.

## Changes

- `V9__foreign_key_indexes.sql`: `ix_mentor_messages_task` (partial, `task_id IS NOT NULL`),
  `ix_discovery_requests_parent` (partial, `parent_id IS NOT NULL`),
  `ix_mentor_conversations_idea_id`. The partial indexes still serve the FK checks
  (`task_id = $1` implies `IS NOT NULL`) and stay small because most rows are null.
  Plain `CREATE INDEX` is fine: Flyway runs at startup, before traffic, and these tables are small
  at the time of the upgrade.
- Housekeeping purges run in batches (`HousekeepingIT.purgesDeleteEverythingAcrossSeveralBatches`).
- Removed `AiUsageRepository.countByReferenceId`: unused, and `ai_usage.reference_id` has no index.

## Every foreign key, checked

All other referencing columns are covered by a primary key, a unique constraint or an index whose
first column is the referencing column: the user-owned tables through `(user_id, …)` indexes, ideas
through `ix_project_ideas_request`, `_parent`, `ix_saved_projects_idea`, `uq_roadmaps_idea_version`,
`ix_exploration_ideas_idea`, the composite primary keys of `project_features` and
`project_technologies`, and roadmap children through `uq_phases_roadmap_phase`, `ix_tasks_roadmap`,
`ix_tasks_phase_position` and `ix_task_dependencies_depends_on`.

## Not measured

- Concurrency (lock waits under load). The batched purges are the change that matters for it.
- Real query text from Hibernate. `explain.sql` mirrors each repository method by hand; the
  N+1 guard (`QueryCountIT`) checks the number of statements per request.
- Settings: the container used `shared_buffers=512MB` and `work_mem=16MB`; the stock
  `postgres:16-alpine` defaults are smaller (128 MB). Reads stayed index-based either way, but a
  production server with more than a few GB of RAM should raise `shared_buffers`.
