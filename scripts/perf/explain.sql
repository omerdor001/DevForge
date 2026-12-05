-- EXPLAIN (ANALYZE, BUFFERS) for every query shape the API and background jobs run, against the
-- data from seed.sql. Writes and deletes run inside a transaction that is rolled back.
-- Each query mirrors a repository method (named in the heading); parameters come from the power
-- user (the tail) unless the heading says "median user".

\set ON_ERROR_STOP on
\pset pager off
SET jit = off; -- JIT start-up noise would dominate millisecond plans

SELECT id AS power_user FROM users WHERE email = 'perf-user-1@example.com' \gset
SELECT id AS median_user FROM users WHERE email = 'perf-user-2500@example.com' \gset
SELECT r.idea_id AS idea, r.id AS roadmap FROM project_roadmaps r
  JOIN mentor_conversations c ON c.idea_id = r.idea_id
  WHERE r.user_id = :'power_user' LIMIT 1 \gset
SELECT id AS conversation FROM mentor_conversations WHERE idea_id = :'idea' LIMIT 1 \gset
SELECT id AS task FROM roadmap_tasks WHERE roadmap_id = :'roadmap' ORDER BY position LIMIT 1 \gset
SELECT id AS request FROM discovery_requests WHERE user_id = :'power_user' ORDER BY created_at DESC LIMIT 1 \gset
SELECT technology_id AS tech FROM project_technologies pt JOIN saved_projects s ON s.idea_id = pt.idea_id
  WHERE s.user_id = :'power_user' LIMIT 1 \gset

\echo '### A1 UserRepository.findByEmail (login)'
EXPLAIN (ANALYZE, BUFFERS) SELECT * FROM users WHERE email = 'perf-user-777@example.com';

\echo '### A2 SessionRevoker: sessions of one principal'
EXPLAIN (ANALYZE, BUFFERS) SELECT primary_id FROM spring_session WHERE principal_name = 'perf-user-1@example.com';

\echo '### D1 DiscoveryRequestRepository.findByUserId (history page 1)'
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM discovery_requests WHERE user_id = :'power_user' ORDER BY created_at DESC, id LIMIT 20;
EXPLAIN (ANALYZE, BUFFERS) SELECT count(*) FROM discovery_requests WHERE user_id = :'power_user';

\echo '### D2 DiscoveryRequestRepository.findByUserIdAndMode'
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM discovery_requests WHERE user_id = :'power_user' AND mode = 'SEARCH'
ORDER BY created_at DESC, id LIMIT 20;

\echo '### D3 ProjectIdeaRepository.findTitlesByDiscoveryRequestIds (titles for a history page)'
EXPLAIN (ANALYZE, BUFFERS)
SELECT discovery_request_id, title FROM project_ideas
WHERE discovery_request_id IN (SELECT id FROM discovery_requests WHERE user_id = :'power_user'
                               ORDER BY created_at DESC LIMIT 20)
ORDER BY rank;

\echo '### D4 countByUserIdAndStatusIn (active-job limit on every AI request)'
EXPLAIN (ANALYZE, BUFFERS)
SELECT count(*) FROM discovery_requests WHERE user_id = :'power_user' AND status IN ('PENDING', 'RUNNING');
EXPLAIN (ANALYZE, BUFFERS)
SELECT count(*) FROM project_roadmaps WHERE user_id = :'power_user' AND status IN ('PENDING', 'RUNNING');

\echo '### D5 AiUsageRepository.sumTokensSince (daily budget, every AI request)'
EXPLAIN (ANALYZE, BUFFERS)
SELECT coalesce(sum(input_tokens + output_tokens), 0) FROM ai_usage
WHERE user_id = :'power_user' AND created_at >= now() - interval '1 day';

\echo '### I1 ProjectIdeaRepository.findByUserId (dashboard: recent ideas)'
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM project_ideas WHERE user_id = :'power_user' ORDER BY created_at DESC, id LIMIT 6;

\echo '### L1 Library, default sort (updated), no filter'
EXPLAIN (ANALYZE, BUFFERS)
SELECT s.*, i.title FROM saved_projects s JOIN project_ideas i ON i.id = s.idea_id
WHERE s.user_id = :'power_user' ORDER BY s.updated_at DESC, s.id LIMIT 20;
EXPLAIN (ANALYZE, BUFFERS)
SELECT count(*) FROM saved_projects s JOIN project_ideas i ON i.id = s.idea_id WHERE s.user_id = :'power_user';

\echo '### L2 Library, status filter (My Projects)'
EXPLAIN (ANALYZE, BUFFERS)
SELECT s.*, i.title FROM saved_projects s JOIN project_ideas i ON i.id = s.idea_id
WHERE s.user_id = :'power_user' AND s.status IN ('PLANNED', 'IN_PROGRESS')
ORDER BY s.updated_at DESC, s.id LIMIT 20;

\echo '### L3 Library, favorites'
EXPLAIN (ANALYZE, BUFFERS)
SELECT s.*, i.title FROM saved_projects s JOIN project_ideas i ON i.id = s.idea_id
WHERE s.user_id = :'power_user' AND s.favorite ORDER BY s.updated_at DESC, s.id LIMIT 20;

\echo '### L4 Library, sort by created'
EXPLAIN (ANALYZE, BUFFERS)
SELECT s.*, i.title FROM saved_projects s JOIN project_ideas i ON i.id = s.idea_id
WHERE s.user_id = :'power_user' ORDER BY s.created_at DESC, s.id LIMIT 20;

\echo '### L5 Library, sort by title'
EXPLAIN (ANALYZE, BUFFERS)
SELECT s.*, i.title FROM saved_projects s JOIN project_ideas i ON i.id = s.idea_id
WHERE s.user_id = :'power_user' ORDER BY i.title, s.id LIMIT 20;

\echo '### L6 Library, text search'
EXPLAIN (ANALYZE, BUFFERS)
SELECT s.*, i.title FROM saved_projects s JOIN project_ideas i ON i.id = s.idea_id
WHERE s.user_id = :'power_user'
  AND (lower(i.title) LIKE '%tool%' ESCAPE '\' OR lower(i.summary) LIKE '%tool%' ESCAPE '\')
ORDER BY s.updated_at DESC, s.id LIMIT 20;

\echo '### L7 Library, technology filter'
EXPLAIN (ANALYZE, BUFFERS)
SELECT s.*, i.title FROM saved_projects s JOIN project_ideas i ON i.id = s.idea_id
WHERE s.user_id = :'power_user'
  AND EXISTS (SELECT 1 FROM project_technologies t WHERE t.idea_id = i.id AND t.technology_id = :'tech')
ORDER BY s.updated_at DESC, s.id LIMIT 20;

\echo '### L8 SavedProjectRepository.findByUserIdAndIdeaIdIn (saved state for a results page)'
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM saved_projects WHERE user_id = :'power_user'
  AND idea_id IN (SELECT id FROM project_ideas WHERE user_id = :'power_user' ORDER BY created_at DESC LIMIT 20);

\echo '### R1 ProjectRoadmapRepository.progressOfCurrent (progress for 20 library cards)'
EXPLAIN (ANALYZE, BUFFERS)
SELECT r.idea_id, r.id, count(t.id), count(t.id) FILTER (WHERE t.status = 'DONE'),
       coalesce(sum(t.effort_hours), 0), coalesce(sum(t.effort_hours) FILTER (WHERE t.status = 'DONE'), 0)
FROM project_roadmaps r
LEFT JOIN roadmap_tasks t ON t.roadmap_id = r.id AND t.status <> 'SKIPPED'
WHERE r.user_id = :'power_user' AND r.is_current
  AND r.idea_id IN (SELECT idea_id FROM saved_projects WHERE user_id = :'power_user'
                    ORDER BY updated_at DESC LIMIT 20)
GROUP BY r.idea_id, r.id;

\echo '### R2 findByIdeaIdAndUserIdAndCurrentTrue + tasks of the roadmap'
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM project_roadmaps WHERE idea_id = :'idea' AND user_id = :'power_user' AND is_current;
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM roadmap_tasks WHERE roadmap_id = :'roadmap' ORDER BY position;

\echo '### M1 MentorConversationRepository.findByUserIdAndIdeaIdOrderByUpdatedAtDesc'
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM mentor_conversations WHERE user_id = :'power_user' AND idea_id = :'idea' ORDER BY updated_at DESC;

\echo '### M2 MentorMessageRepository: newest page of a conversation'
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM mentor_messages WHERE conversation_id = :'conversation' AND seq < 2147483647
ORDER BY seq DESC LIMIT 31;

\echo '### E1 ProjectExplorationRepository.findForIdea'
EXPLAIN (ANALYZE, BUFFERS)
SELECT DISTINCT e.* FROM project_explorations e JOIN exploration_ideas l ON l.exploration_id = e.id
WHERE e.user_id = :'power_user' AND l.idea_id = :'idea' ORDER BY e.created_at DESC;

\echo '### W1 Delete one roadmap task (mentor_messages.task_id is ON DELETE SET NULL)'
BEGIN;
EXPLAIN (ANALYZE, BUFFERS) DELETE FROM roadmap_tasks WHERE id = :'task';
ROLLBACK;

\echo '### W2 Delete one history entry (discovery_requests.parent_id is ON DELETE SET NULL)'
BEGIN;
EXPLAIN (ANALYZE, BUFFERS) DELETE FROM discovery_requests WHERE id = :'request';
ROLLBACK;

\echo '### W3 Delete the power user account (every cascade)'
BEGIN;
EXPLAIN (ANALYZE, BUFFERS) DELETE FROM users WHERE id = :'power_user';
ROLLBACK;

\echo '### W4 Delete a median user account'
BEGIN;
EXPLAIN (ANALYZE, BUFFERS) DELETE FROM users WHERE id = :'median_user';
ROLLBACK;

\echo '### J1 Startup: fail interrupted jobs (three tables)'
BEGIN;
EXPLAIN (ANALYZE, BUFFERS) UPDATE discovery_requests SET status = 'FAILED', error_code = 'JOB_INTERRUPTED',
  completed_at = now() WHERE status IN ('PENDING', 'RUNNING');
EXPLAIN (ANALYZE, BUFFERS) UPDATE project_roadmaps SET status = 'FAILED', error_code = 'JOB_INTERRUPTED',
  completed_at = now() WHERE status IN ('PENDING', 'RUNNING');
EXPLAIN (ANALYZE, BUFFERS) UPDATE project_explorations SET status = 'FAILED', error_code = 'JOB_INTERRUPTED',
  completed_at = now() WHERE status IN ('PENDING', 'RUNNING');
ROLLBACK;

\echo '### H1 Housekeeping: purge unsaved ideas older than 90 days'
BEGIN;
EXPLAIN (ANALYZE, BUFFERS)
DELETE FROM project_ideas i
WHERE i.created_at < now() - interval '90 days'
  AND NOT EXISTS (SELECT 1 FROM saved_projects s WHERE s.idea_id = i.id)
  AND NOT EXISTS (SELECT 1 FROM project_roadmaps r WHERE r.idea_id = i.id)
  AND NOT EXISTS (SELECT 1 FROM mentor_conversations c WHERE c.idea_id = i.id);
\echo '### H2 Housekeeping: purge empty history entries (same transaction, after H1)'
EXPLAIN (ANALYZE, BUFFERS)
DELETE FROM discovery_requests d
WHERE d.created_at < now() - interval '90 days' AND d.status IN ('SUCCEEDED', 'FAILED')
  AND NOT EXISTS (SELECT 1 FROM project_ideas i WHERE i.discovery_request_id = d.id);
ROLLBACK;

\echo '### H3 Housekeeping: purge unused custom technologies'
BEGIN;
EXPLAIN (ANALYZE, BUFFERS)
DELETE FROM technologies t WHERE NOT t.curated
  AND NOT EXISTS (SELECT 1 FROM profile_technologies p WHERE p.technology_id = t.id)
  AND NOT EXISTS (SELECT 1 FROM project_technologies p WHERE p.technology_id = t.id);
ROLLBACK;
