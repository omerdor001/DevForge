-- Production-sized synthetic data for the EXPLAIN review (docs/performance/explain-review.md).
-- Run against an EMPTY, freshly migrated database only (scripts/perf/run.sh does this in a
-- throwaway container). Never run it against a real deployment.
--
-- Shape: about a year of a successful small product.
--   5,000 users, 15 discovery requests each, 4 ideas per request       -> 75k requests, 300k ideas
--   3 features and 3 technologies per idea                              -> 900k + 900k rows
--   5 saved ideas per user, 60% of them with a roadmap (5 phases, 10 tasks)
--   30% of saved ideas with a mentor conversation of 20 messages
--   1 exploration per 4 users, AI usage rows for every request and roadmap
-- Plus one power user (user 1) with about 40x the typical activity, so per-user queries are
-- measured at the tail as well as the median.

\set ON_ERROR_STOP on
SET synchronous_commit = off;
-- Skip foreign-key triggers while loading: the data is consistent by construction, and the
-- checks would multiply the load time. Superuser only, which the throwaway container is.
SET session_replication_role = replica;

-- ---------------------------------------------------------------- users
CREATE TEMP TABLE u AS
SELECT gen_random_uuid() AS id, n, (n = 1) AS power
FROM generate_series(1, 5000) n;

INSERT INTO users (id, email, password_hash, display_name, role, onboarding_completed, created_at,
                   email_verified_at)
SELECT id, 'perf-user-' || n || '@example.com', '{noop}x', 'User ' || n, 'USER', true,
       now() - interval '400 days', now() - interval '399 days'
FROM u;

INSERT INTO user_settings (user_id) SELECT id FROM u;

-- ---------------------------------------------------------------- discovery history
CREATE TEMP TABLE req AS
SELECT gen_random_uuid() AS id, u.id AS user_id,
       (ARRAY['SEARCH', 'GENERATE', 'SURPRISE', 'VARIANT'])[1 + (r % 4)] AS mode,
       now() - random() * interval '365 days' AS created_at
FROM u
CROSS JOIN LATERAL generate_series(1, CASE WHEN u.power THEN 600 ELSE 15 END) r;

INSERT INTO discovery_requests (id, user_id, mode, query_text, status, created_at, completed_at,
                                prompt_id, prompt_version, model)
SELECT id, user_id, mode, 'A practical project about topic ' || (random() * 1000)::int,
       CASE WHEN random() < 0.03 THEN 'FAILED' ELSE 'SUCCEEDED' END,
       created_at, created_at + interval '20 seconds', 'discovery.search', 1, 'gpt-5-mini'
FROM req;

-- A few refinements point at their parent request.
UPDATE discovery_requests d SET parent_id = p.prev
FROM (SELECT id, lag(id) OVER (PARTITION BY user_id ORDER BY created_at) AS prev FROM req) p
WHERE d.id = p.id AND p.prev IS NOT NULL AND random() < 0.1;

-- ---------------------------------------------------------------- ideas
CREATE TEMP TABLE idea AS
SELECT gen_random_uuid() AS id, req.user_id, req.id AS request_id, k AS rank, req.created_at
FROM req CROSS JOIN generate_series(1, 4) k;

INSERT INTO project_ideas (id, user_id, discovery_request_id, rank, title, summary, difficulty, duration,
                           estimated_hours, project_type, category, complexity, match_explanation,
                           details, details_schema_version, created_at)
SELECT id, user_id, request_id, rank,
       'Idea ' || left(id::text, 8),
       'A tool that helps developers with problem ' || left(id::text, 8) || '.',
       (ARRAY['BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'])[1 + (rank % 4)],
       (ARRAY['WEEKEND', 'ONE_TO_TWO_WEEKS', 'ONE_MONTH', 'TWO_TO_THREE_MONTHS'])[rank],
       20 + rank * 20, 'DEVELOPER_TOOL', 'Developer tooling', 'MEDIUM',
       'Matches the request.', '{"architectureOverview": "A modular monolith."}', 1, created_at
FROM idea;

INSERT INTO project_features (idea_id, position, title, description, is_mvp)
SELECT idea.id, p, 'Feature ' || p, 'What feature ' || p || ' does.', p < 3
FROM idea CROSS JOIN generate_series(0, 2) p;

CREATE TEMP TABLE tech AS
SELECT id, row_number() OVER (ORDER BY slug) - 1 AS i, count(*) OVER () AS total FROM technologies;

INSERT INTO project_technologies (idea_id, technology_id, role, reason)
SELECT idea.id, tech.id, (ARRAY['LANGUAGE', 'BACKEND', 'DATABASE'])[1 + r], 'Fits the problem.'
FROM idea
CROSS JOIN generate_series(0, 2) r
JOIN tech ON tech.i = (abs(hashtext(idea.id::text)) + r * 7) % tech.total;

-- ---------------------------------------------------------------- library
CREATE TEMP TABLE saved AS
SELECT gen_random_uuid() AS id, x.user_id, x.idea_id, x.created_at, x.rn
FROM (SELECT idea.user_id, idea.id AS idea_id, idea.created_at,
             row_number() OVER (PARTITION BY idea.user_id ORDER BY random()) AS rn
      FROM idea) x
JOIN u ON u.id = x.user_id
WHERE x.rn <= CASE WHEN u.power THEN 200 ELSE 5 END;

INSERT INTO saved_projects (id, user_id, idea_id, status, favorite, created_at, updated_at, status_changed_at)
SELECT id, user_id, idea_id,
       (ARRAY['IDEA', 'PLANNED', 'IN_PROGRESS', 'COMPLETED', 'ARCHIVED'])[1 + (rn % 5)],
       rn % 3 = 0, created_at, created_at + interval '1 day', created_at + interval '1 day'
FROM saved;

-- ---------------------------------------------------------------- roadmaps
CREATE TEMP TABLE rm AS
SELECT gen_random_uuid() AS id, user_id, idea_id, created_at FROM saved WHERE random() < 0.6;

INSERT INTO project_roadmaps (id, idea_id, user_id, version_no, is_current, status, timeframe, hours_per_week,
                              summary, created_at, completed_at, prompt_id, prompt_version, model)
SELECT id, idea_id, user_id, 1, true, 'SUCCEEDED', 'ONE_MONTH', 10, 'Build it in phases.',
       created_at, created_at + interval '30 seconds', 'roadmap.generate', 1, 'gpt-5-mini'
FROM rm;

CREATE TEMP TABLE ph AS
SELECT gen_random_uuid() AS id, rm.id AS roadmap_id, p,
       (ARRAY['PLANNING', 'DESIGN', 'DEVELOPMENT', 'TESTING', 'DEPLOYMENT'])[p + 1] AS phase
FROM rm CROSS JOIN generate_series(0, 4) p;

INSERT INTO roadmap_phases (id, roadmap_id, phase, position, summary)
SELECT id, roadmap_id, phase, p, 'Goal of the phase.' FROM ph;

CREATE TEMP TABLE task AS
SELECT gen_random_uuid() AS id, ph.roadmap_id, ph.id AS phase_id, ph.p * 2 + t AS n, t
FROM ph CROSS JOIN generate_series(0, 1) t;

INSERT INTO roadmap_tasks (id, roadmap_id, phase_id, title, effort_hours, priority, status, scope, position)
SELECT id, roadmap_id, phase_id, 'Task ' || n, 3 + n, 'HIGH',
       (ARRAY['TODO', 'IN_PROGRESS', 'DONE', 'DONE', 'SKIPPED'])[1 + (abs(hashtext(id::text)) % 5)],
       CASE WHEN n < 8 THEN 'MVP' ELSE 'OPTIONAL' END, t
FROM task;

-- Each task depends on the previous one.
INSERT INTO task_dependencies (task_id, depends_on_task_id)
SELECT a.id, b.id FROM task a JOIN task b ON b.roadmap_id = a.roadmap_id AND b.n = a.n - 1;

-- ---------------------------------------------------------------- mentor
CREATE TEMP TABLE conv AS
SELECT gen_random_uuid() AS id, saved.user_id, saved.idea_id, saved.created_at
FROM saved WHERE random() < 0.3;

INSERT INTO mentor_conversations (id, user_id, idea_id, title, message_count, created_at, updated_at)
SELECT id, user_id, idea_id, 'Planning', 20, created_at, created_at + interval '2 days' FROM conv;

CREATE TEMP TABLE first_task AS
SELECT DISTINCT ON (rm.idea_id) rm.idea_id, task.id AS task_id
FROM rm JOIN task ON task.roadmap_id = rm.id ORDER BY rm.idea_id, task.n;

INSERT INTO mentor_messages (id, conversation_id, seq, role, content, task_id, model, created_at)
SELECT gen_random_uuid(), conv.id, s, CASE WHEN s % 2 = 1 THEN 'USER' ELSE 'ASSISTANT' END,
       repeat('A thoughtful message about the project. ', 10),
       CASE WHEN s % 5 = 1 THEN ft.task_id END, 'gpt-5-mini', conv.created_at + s * interval '1 minute'
FROM conv
CROSS JOIN generate_series(1, 20) s
LEFT JOIN first_task ft ON ft.idea_id = conv.idea_id;

-- ---------------------------------------------------------------- explorations
CREATE TEMP TABLE ex AS
SELECT gen_random_uuid() AS id, s.user_id, s.created_at
FROM (SELECT DISTINCT ON (user_id) user_id, created_at FROM saved ORDER BY user_id, random()) s
WHERE random() < 0.25;

INSERT INTO project_explorations (id, user_id, kind, status, content, created_at, completed_at)
SELECT id, user_id, 'COMPARISON', 'SUCCEEDED', '{}', created_at, created_at + interval '1 minute' FROM ex;

INSERT INTO exploration_ideas (exploration_id, idea_id, position)
SELECT ex.id, s.idea_id, s.rn - 1
FROM ex JOIN saved s ON s.user_id = ex.user_id AND s.rn <= 2;

-- ---------------------------------------------------------------- AI usage and sessions
INSERT INTO ai_usage (id, user_id, operation, provider, model, prompt_id, prompt_version, input_tokens,
                      output_tokens, estimated_cost_usd, latency_ms, outcome, reference_id, created_at)
SELECT gen_random_uuid(), user_id, 'discovery', 'openai', 'gpt-5-mini', 'discovery.search', 1, 1200, 3400,
       0.0071, 18000, 'SUCCESS', id, created_at
FROM req
UNION ALL
SELECT gen_random_uuid(), user_id, 'roadmap', 'openai', 'gpt-5-mini', 'roadmap.generate', 1, 1500, 4000,
       0.0084, 25000, 'SUCCESS', id, created_at
FROM rm;

-- One live session per 10 users.
INSERT INTO spring_session (primary_id, session_id, creation_time, last_access_time, max_inactive_interval,
                            expiry_time, principal_name)
SELECT gen_random_uuid()::text, gen_random_uuid()::text, 0, 0, 604800,
       (extract(epoch FROM now()) * 1000)::bigint + (random() * 604800000)::bigint,
       'perf-user-' || n || '@example.com'
FROM u WHERE n % 10 = 1;

SET session_replication_role = DEFAULT;
VACUUM ANALYZE;

SELECT relname AS "table", n_live_tup AS rows
FROM pg_stat_user_tables WHERE n_live_tup > 0 ORDER BY n_live_tup DESC;
