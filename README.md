# DevForge

AI-powered platform that helps developers discover, evaluate, plan and build meaningful software
projects. See [PLAN.md](PLAN.md) for the architecture and [ROADMAP.md](ROADMAP.md) for delivery
milestones.

> **Status: Milestone 7 (AI project mentor) complete. The MVP feature set has been in place since Milestone 5.**
> - **Milestone 1:** accounts, sessions and settings.
> - **Milestone 2:** onboarding and the developer profile.
> - **Milestone 3:** the **Discover** page.
>   - **Search mode:** natural-language query, optional filters, example searches, Surprise me, Refine.
>   - **Generate mode:** a guided wizard where every step can be skipped.
>   - **Background jobs:** AI requests run asynchronously and the page polls for the result.
>   - **Results:** an "Interpreted as" summary, the assumptions the AI made, and 3–5 ranked project cards. Each card opens a detail page covering all 17 sections from the spec.
>
> - **Milestone 4:** project management.
>   - **Library:** save and unsave ideas, favorites, statuses (Idea, Planned, In progress, Completed, Archived) and notes, all with optimistic updates.
>   - **Saved Ideas** and **My Projects** pages: status-based views, text search, technology and difficulty filters, sorting and paging.
>   - **History:** a drawer on Discover reopens a past search or generation so you can keep refining it, or deletes it.
>   - **Dashboard:** active projects, favorites, recent ideas and recent searches, with an empty state for new users.
>   - **Idea actions:** generate alternative versions of an idea, and delete an idea (with confirmation).
>
> - **Milestone 5:** AI roadmaps.
>   - **Generation:** a phased roadmap (Planning, Design, Development, Testing, Deployment) sized to a timeframe and weekly hours, with MVP and optional tasks, effort, priority, dependencies and acceptance criteria.
>   - **Tracking:** check tasks off, edit them in a side sheet, add custom tasks, delete them, and reorder or move them between phases (drag and drop, or the move buttons). Progress bars per phase and overall.
>   - **Versions:** regenerate or refine a roadmap; the previous version is kept, and finished tasks carry over.
>   - **Progress everywhere:** library cards and the dashboard show roadmap progress and a "Continue" link. The first roadmap moves a project to Planned.
>
> - **Milestone 6:** comparison and learning.
>   - **Compare ideas:** add 2–3 ideas to the compare tray from any card or idea page. The comparison shows facts (difficulty, duration, stack) side by side, rubric scores labelled as estimates with an expandable "How we score" panel, strengths and weaknesses, and a recommendation based on your goals.
>   - **Architecture Challenge:** the same project designed at Junior, Mid-level and Senior levels, each with components, a component diagram, technology choices, data flow, trade-offs, complexity, operations and when it fits.
>   - **Tech Stack Experimenter:** compare 2–3 stacks you choose (or let it suggest three) on seven criteria, with your skills taken into account, and "Adopt this stack" to generate a variant of the idea built with it.
>   - **History:** every exploration is saved and listed on the idea page, and can be reopened or deleted.
>
> - **Milestone 7:** the AI project mentor.
>   - **Conversations per project:** start as many as you like from the idea or roadmap page; each keeps its history.
>   - **Project-aware answers:** the mentor sees the idea, the chosen stack, the current roadmap with progress and the current phase, and your profile. It explains, reviews and breaks work down rather than writing the project for you.
>   - **Quick actions from a task:** "Break it down" and "Suggest tests" in the task editor open the mentor focused on that task.
>   - **Long conversations:** older turns are summarised automatically so the mentor keeps the thread without unbounded context.
>   - **Safe rendering:** answers are Markdown with code blocks; raw HTML, images and script links are never rendered.
>
> - **Milestone 8:** quality and deployment (coverage gates, Playwright smoke tests, email verification and password reset, query review, production Compose).
>
> - **Milestone 9:** roadmap export and calendar estimates.
>   - **Estimates:** from today and your weekly hours, each open task, phase and the whole roadmap gets an estimated finish date. Done and skipped tasks don't count.
>   - **Markdown:** download the roadmap as a checklist with progress, dates, dependencies and acceptance criteria.
>   - **GitHub Issues:** one issue per open task (acceptance criteria as a checklist, dependencies as `#links`, labels `devforge` and the phase). Exporting again only creates issues for new tasks. Needs `GITHUB_TOKEN`.

## Stack

| Layer | Technology |
|---|---|
| Frontend | React 19, TypeScript 5.9, Vite 8, Tailwind CSS 4, shadcn/ui (Radix), TanStack Query, React Router 7, react-hook-form + zod |
| Backend | Java 21, Spring Boot 4.1 (Spring MVC, Security, Data JPA/Hibernate, Session JDBC), springdoc-openapi, Bucket4j |
| Database | PostgreSQL 16, Flyway migrations |
| Tooling | Docker / Docker Compose, GitHub Actions, JUnit 5 + Testcontainers, Vitest + Testing Library + MSW, oxlint, Prettier |

## Repository layout

```
backend/     Spring Boot API (Maven wrapper included)
frontend/    React SPA
docker/      Dockerfiles and nginx config (SPA + /api reverse proxy)
docs/        openapi.json (exported by the backend tests; source of the frontend API types)
PLAN.md      Architecture and design decisions
ROADMAP.md   Milestones, checklists and exit criteria
docs/deployment.md                    Production deployment, TLS, backups, upgrades
docs/security/asvs-l1-checklist.md    Security controls with evidence and owner actions
```

## Running locally

### Option A: everything in Docker

```bash
cp .env.example .env          # optional; defaults work for local use
docker compose up --build
```

Open http://localhost:3000. nginx serves the SPA and proxies `/api` to the backend, so the browser
sees a single origin.

### Option B: dev servers (hot reload)

Prerequisites: JDK 21+, Node 22+, Docker (for PostgreSQL).

```bash
docker compose up -d postgres

# API on http://localhost:8080 (Flyway migrates on startup)
cd backend
./mvnw spring-boot:run            # Windows: mvnw.cmd spring-boot:run

# Email links (verification, password reset) are printed in this log while SMTP_HOST is unset.
# Start with APP_BASE_URL=http://localhost:5173 so they open the dev server.

# SPA on http://localhost:5173 (Vite proxies /api to :8080; set VITE_API_PROXY_TARGET to change)
cd frontend
npm install
npm run dev
```

### Run the MVP

1. Put a real key in `.env`: `OPENAI_API_KEY=sk-...` (without it, AI pages show "AI not configured").
2. `docker compose up --build` and open http://localhost:3000.
3. Register, then complete (or skip) onboarding.
4. **Discover:** search in your own words or use the guided generator. Open an idea's detail page.
5. **Save** the idea, star it, set a status and notes; find it again under **Saved Ideas** or **My Projects**.
6. On the idea page choose **Create roadmap**, pick a timeframe and weekly hours, and generate.
7. Check tasks off, reorder them, add your own; watch the progress on the roadmap, the library and the dashboard.

All data lives in PostgreSQL (the `postgres-data` volume), so it survives restarts.

- Swagger UI: http://localhost:8080/api/swagger-ui.html
- OpenAPI JSON: http://localhost:8080/api/docs
- Health: http://localhost:8080/actuator/health

## Tests

```bash
cd backend && ./mvnw verify   # unit + integration tests (*IT, need Docker) and coverage report
cd frontend && npm test       # component and API-client tests (MSW)
cd frontend && npm run typecheck && npm run lint
cd frontend && npm run build && npm run size   # production build and gzip bundle budget
```

- **Coverage:** `./mvnw verify` merges unit and integration test coverage into
  `backend/target/site/jacoco/index.html`. CI publishes it as an artifact and a per-package summary.
- **End-to-end smoke:** Playwright drives the Compose stack (nginx, SPA, API, PostgreSQL) through
  register → discover → save → roadmap → check off a task. WireMock stands in for OpenAI, so no key
  is needed. CI runs it on every push.

  ```bash
  docker compose -f docker-compose.yml -f docker-compose.e2e.yml up -d --build --wait
  cd e2e && npm ci && npx playwright install chromium && npm test
  docker compose -f docker-compose.yml -f docker-compose.e2e.yml down -v
  ```

  The stub responses in `e2e/wiremock/__files` are the backend's own test fixtures
  (`AiOutputs.valid()`, `RoadmapOutputs.valid()`) wrapped in a Chat Completions envelope.
- **Query plans:** `scripts/perf/run.sh` loads production-sized synthetic data into a throwaway
  PostgreSQL container and runs `EXPLAIN ANALYZE` on every query shape; results and decisions are in
  [docs/performance/explain-review.md](docs/performance/explain-review.md).
- **N+1 guard:** `QueryCountIT` checks that list endpoints run the same number of SQL statements for
  2 items as for 8.
- **Bundle budget:** `npm run size` fails when the entry chunk exceeds 180 kB gzip, any lazy chunk
  100 kB, or all JavaScript 400 kB. Pages are code-split per route.
- **Dependencies:** Dependabot opens weekly update PRs; CI runs `npm audit` for production dependencies.

`./mvnw verify` also re-exports `docs/openapi.json`. After changing the API, regenerate the
frontend types and commit both files. CI fails if either one is stale.

```bash
cd frontend && npm run gen:api
```

## Configuration

All configuration comes from environment variables. [.env.example](.env.example) lists every
variable. In development, `application.yml` falls back to local defaults. With
`SPRING_PROFILES_ACTIVE=prod`, those fallbacks are removed: the app refuses to start without
database credentials, forces `Secure` cookies, trusts forwarded headers from the proxy, disables
Swagger (unless `OPENAPI_ENABLED=true`) and logs in structured JSON (ECS).

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | local `devforge` database | PostgreSQL connection |
| `COOKIE_SECURE` | `false` (`true` in prod) | `Secure` flag on the session cookie |
| `SESSION_TIMEOUT` | `7d` | Idle session timeout |
| `ALLOWED_ORIGINS` | empty | CORS origins. Leave empty for same-origin deployments. |
| `RATE_LIMIT_LOGIN_PER_IP` / `_PER_EMAIL` | `10` / `10` | Login attempts per minute |
| `RATE_LIMIT_REGISTER_PER_IP` | `5` | Registrations per minute per IP |
| `OPENAI_API_KEY` | empty | Enables AI features. Without it, AI endpoints return 503 `AI_PROVIDER_NOT_CONFIGURED`. |
| `OPENAI_MODEL` / `OPENAI_FAST_MODEL` | `gpt-5-mini` / `gpt-5-nano` | Models for the standard and fast tiers |
| `OPENAI_BASE_URL` | `https://api.openai.com/v1` | For proxies or OpenAI-compatible gateways |
| `OPENAI_REASONING_EFFORT` | `low` | Sent as `reasoning_effort`; empty to omit |
| `AI_DISCOVERY_PER_HOUR` | `15` | Discovery requests per user per hour |
| `AI_DAILY_TOKEN_BUDGET` | `300000` | Tokens per user per UTC day (0 disables the budget) |
| `AI_ROADMAP_PER_HOUR` | `10` | Roadmap generations per user per hour |
| `AI_EXPLORE_PER_HOUR` | `10` | Comparisons, architecture challenges and stack experiments per user per hour |
| `AI_MENTOR_PER_HOUR` | `60` | Mentor questions per user per hour |
| `UNSAVED_IDEA_RETENTION` | `0s` (keep) | Delete ideas nobody saved after this long, e.g. `30d`. Ideas with a roadmap or mentor conversation are never deleted. |
| `HOUSEKEEPING_ENABLED` / `HOUSEKEEPING_CRON` | `true` / `0 30 3 * * *` | Daily clean-up of old unsaved ideas (if a retention is set) and unused custom technologies |
| `APP_BASE_URL` | `http://localhost:3000` | Public URL of the app, used in email links (required in prod; `http://localhost:5173` with the Vite dev server) |
| `SMTP_HOST` / `SMTP_PORT` / `SMTP_USERNAME` / `SMTP_PASSWORD` | empty / `587` | SMTP relay for verification and password-reset email. Without a host, emails are written to the log in development and dropped in prod. |
| `SMTP_AUTH` / `SMTP_STARTTLS` | `true` / `true` | SMTP authentication and STARTTLS |
| `MAIL_FROM` | `DevForge <no-reply@localhost>` | Sender address (required in prod) |
| `GITHUB_TOKEN` | empty | Fine-grained token with "Issues: read and write" on the repositories you export to. Without it, the GitHub export returns 503 `GITHUB_NOT_CONFIGURED`; Markdown export always works. |
| `GITHUB_API_URL` | `https://api.github.com` | GitHub API base (GitHub Enterprise: `https://HOST/api/v3`) |
| `MAIL_HEALTH_ENABLED` | `false` | Include the SMTP check in `/actuator/health` |
| `ACTUATOR_EXPOSURE` | `health,info` | Actuator endpoints to expose; add `prometheus` for metrics (never route `/actuator` publicly) |

## API (v1)

Base path `/api/v1`. Errors are RFC 9457 `application/problem+json` with a stable `code`, and
validation errors add `errors: [{field, message}]`. State-changing requests must send the
`X-XSRF-TOKEN` header with the value of the `XSRF-TOKEN` cookie.

| Method | Path | Description |
|---|---|---|
| GET | `/auth/csrf` | Issue the `XSRF-TOKEN` cookie (204) |
| POST | `/auth/register` | Create an account and start a session (201) |
| POST | `/auth/login` | Start a session (rate limited) |
| POST | `/auth/logout` | End the session (204) |
| POST | `/auth/verify-email` | `{token}` from the verification email (204; 400 `TOKEN_INVALID`) |
| POST | `/auth/password-reset` | `{email}`; emails a reset link. Always 202 (no account enumeration) |
| POST | `/auth/password-reset/confirm` | `{token, newPassword}`; signs out every session (204; 400 `TOKEN_INVALID`) |
| POST | `/me/verification-email` | Send a new verification link (202, 3 per hour) |
| GET | `/me` | The current user |
| GET / PUT | `/settings` | Theme and default discovery mode |
| PUT | `/me/password` | Change password (needs the current one); signs out other sessions (204) |
| DELETE | `/me` | Delete the account and all data (body `{password}`); ends every session (204) |
| GET | `/profile` | Developer profile (404 `NOT_FOUND` until created) |
| PUT | `/profile` | Create or replace the profile; completes onboarding |
| POST | `/profile/skip-onboarding` | Finish onboarding without a profile (204) |
| GET | `/profile/options` | Values and labels for every profile field, plus the curated technology catalog |
| GET | `/technologies?query=&category=&limit=` | Search the curated catalog |
| POST | `/discovery/search` | `{query, filters?}`, 202 with a `PENDING` request (and a `Location` header) |
| POST | `/discovery/generate` | Guided generator config (null fields = "let AI recommend"), 202 |
| POST | `/discovery/surprise` | Ideas from the profile alone, 202 |
| POST | `/discovery/requests/{id}/refine` | `{instruction, filters?}`, 202 with a child request |
| GET | `/discovery/requests/{id}` | Poll: status, interpretation, assumptions, ranked ideas, error |
| GET | `/discovery/options` | Values and labels for filters and the wizard, plus example searches |
| GET | `/discovery/requests?mode=&page=&size=` | History, newest first, with the titles of the resulting ideas |
| DELETE | `/discovery/requests/{id}` | Delete a history entry and its unsaved ideas (204). 409 `JOB_RUNNING` while running. |
| GET | `/ideas/{id}` | Full idea detail, including the library entry (`summary.saved`) |
| GET | `/ideas?recent=true&page=&size=` | The user's ideas, newest first |
| DELETE | `/ideas/{id}` | Delete an idea and its library entry; variants of it are kept (204) |
| POST | `/ideas/{id}/variants` | `{instruction?}`, 202 with a `VARIANT` discovery request (3 alternative versions) |
| GET | `/saved-projects?status=&favorite=&difficulty=&tech=&q=&sort=&page=&size=` | Search the library. `status` may repeat; `sort` is `UPDATED`, `CREATED` or `TITLE`. |
| GET | `/saved-projects/options` | Status values and labels |
| GET | `/saved-projects/{ideaId}` | One library entry with notes |
| PUT | `/saved-projects/{ideaId}` | Save an idea (idempotent) |
| PATCH | `/saved-projects/{ideaId}` | `{status?, favorite?, notes?, version}`; a stale `version` returns 409 `CONFLICT_VERSION` |
| DELETE | `/saved-projects/{ideaId}` | Unsave (idempotent, 204); the idea is kept |
| POST | `/ideas/{id}/roadmaps` | `{timeframe?, hoursPerWeek?, refinement?}`, 202 with a `PENDING` roadmap version. 409 `JOB_RUNNING` while one is generating. |
| GET | `/roadmaps/{id}` | Poll: a roadmap version with phases, tasks and progress |
| GET | `/ideas/{id}/roadmap` | The current roadmap (404 until one succeeded) |
| GET | `/ideas/{id}/roadmaps` | All versions, newest first |
| GET | `/roadmaps/options` | Labels for phases, priorities, statuses, scopes and timeframes |
| PATCH | `/tasks/{taskId}` | `{title?, description?, effortHours?, priority?, status?, scope?, acceptanceCriteria?, dependsOn?, version}`; returns the roadmap |
| POST | `/roadmaps/{id}/tasks` | Add a custom task `{phaseId, title, …}`; returns the roadmap |
| DELETE | `/tasks/{taskId}` | Delete a task; returns the roadmap |
| POST | `/explore/compare` | `{ideaIds}` (2–3 of your ideas), 202 with a `PENDING` exploration |
| POST | `/ideas/{id}/architecture-challenge` | 202 with a `PENDING` exploration (Junior, Mid, Senior) |
| POST | `/ideas/{id}/stack-experiments` | `{stacks?}` (2–3 lists of technologies; omit for suggestions), 202 |
| GET | `/explorations/{id}` | Poll: status and result (`comparison`, `architecture` or `stackExperiment`) |
| DELETE | `/explorations/{id}` | 204; 409 `JOB_RUNNING` while running |
| GET | `/ideas/{id}/explorations?kind=` | Explorations involving the idea, newest first |
| POST | `/explorations/{id}/stacks/{key}/adopt` | 202 with a `VARIANT` discovery request built with that stack |
| GET | `/explore/options` | Scoring rubrics (what 1 and 5 mean for each criterion) and labels |
| POST | `/ideas/{id}/mentor/conversations` | `{title?}`, 201 |
| GET | `/ideas/{id}/mentor/conversations` | Conversations about the idea, most recently active first |
| GET / DELETE | `/mentor/conversations/{cid}` | One conversation / delete it (204) |
| GET | `/mentor/conversations/{cid}/messages?before=&size=` | Newest page first, each page oldest first; `before` is a message `seq` |
| POST | `/mentor/conversations/{cid}/messages` | `{content, taskId?}` (at most 8000 characters). Synchronous; returns the stored question and answer. Rate limited. |
| PUT | `/roadmaps/{id}/phases/{phaseId}/order` | `{taskIds}`: the phase's full new order; ids from other phases move those tasks; returns the roadmap |
| GET | `/roadmaps/{id}/export/markdown` | The roadmap as a `text/markdown` attachment |
| POST | `/roadmaps/{id}/export/github` | `{repository: "owner/name"}`: an issue per open task without one in that repository; returns `{repository, created, existing, skipped}`. 10 per hour. |

Lists return `{items, page, size, totalItems, totalPages}` (`page` is zero-based; `size` is capped at 50).

Error codes so far: `VALIDATION_FAILED`, `MALFORMED_REQUEST`, `UNAUTHENTICATED`,
`BAD_CREDENTIALS`, `CSRF_INVALID`, `FORBIDDEN`, `NOT_FOUND`, `EMAIL_TAKEN`, `CONFLICT_VERSION`, `JOB_RUNNING`,
`RATE_LIMITED`, `TOO_MANY_JOBS`, `AI_PROVIDER_NOT_CONFIGURED`, `AI_PROVIDER_UNAVAILABLE`,
`AI_INVALID_OUTPUT`, `AI_REFUSED`, `AI_BUDGET_EXCEEDED`, `JOB_INTERRUPTED` (stored on failed jobs),
`GITHUB_NOT_CONFIGURED`, `GITHUB_EXPORT_FAILED`,
`INTERNAL_ERROR`.

## Security model (Milestone 1)

- Server-side sessions stored in PostgreSQL (Spring Session JDBC). The `DEVFORGE_SESSION` cookie
  is `HttpOnly` and `SameSite=Lax`, and `Secure` in production. The session id rotates on login
  (fixation protection).
- CSRF uses the cookie-to-header pattern and is enforced on every state-changing request,
  including login and registration. The token rotates on login.
- Passwords are hashed with Argon2id (bcrypt is accepted for legacy hashes). The policy requires
  10–128 characters and rejects common passwords. Login errors don't reveal whether an email is
  registered.
- Login and registration are rate limited (Bucket4j, in memory).
- Responses carry CSP, `X-Frame-Options: DENY`, `nosniff` and `Referrer-Policy` headers, plus an
  `X-Request-Id` that also appears in the logs.
- No secrets are in the repository. `.env` is git-ignored.

## Decisions and assumptions made during Milestone 1

These follow [PLAN.md §0.2](PLAN.md). Deviations:

- **Spring Boot 4.1** (current release line) instead of 3.x. It uses Jackson 3, the modular
  starters and Testcontainers 2.
- **npm** instead of pnpm. Corepack could not install pnpm without admin rights on the dev
  machine, and npm ships with Node.
- **TypeScript 5.9** instead of the TypeScript 7 template default. `openapi-typescript` needs the
  TypeScript JS API, which the native TS 7 compiler doesn't provide yet.
- **oxlint** (from the Vite template) instead of ESLint.
- **Emails** are normalised to lower case and enforced by a `CHECK` constraint, instead of using
  the `citext` extension.
- **Structured logging** uses Spring Boot's built-in ECS format instead of logstash-encoder.

## How AI discovery works

1. **Submission.** `POST /discovery/*` validates the input and fails fast if the provider isn't configured, the user has 2 jobs running, the daily token budget is spent, or the hourly rate limit is hit. It then stores a `PENDING` request, queues the job on a bounded executor, and returns 202.
2. **Prompt.** The worker renders the versioned prompt from `backend/src/main/resources/prompts/discovery/v1.*.md`. The prompt includes:
   - the system rules (quality bar, the difficulty definitions from the spec, a list of banned generic ideas, and "monolith by default");
   - the developer's text, wrapped in `<user_request>` and marked as data rather than instructions;
   - the active filters or wizard settings;
   - the profile summary;
   - five randomly chosen angles, so the ideas differ from each other.
3. **Model call.** `AiGateway` calls OpenAI Chat Completions with a strict JSON Schema. The schema is generated from the `DiscoveryOutput` Java records. Transient errors are retried with backoff.
4. **Validation.** Every reply is checked twice. The output must parse into the records and pass bean validation (3–5 ideas, required fields, list sizes). It must also pass the domain rules: distinct titles and stacks, no generic tutorial projects, at least one MVP feature, and honouring explicit difficulty, duration and must-include choices. On failure, the problems are sent back to the model **once** for a repair. If the repair also fails, the job ends as `AI_INVALID_OUTPUT` and nothing is saved.
5. **Accounting.** Every provider call writes an `ai_usage` row: model snapshot, tokens, estimated cost, latency and outcome. Logs record operation, prompt version, model and token counts, but never prompts, completions or keys.
6. **Saving.** Ideas are sanitised and truncated, their stacks are matched to the technology catalog, and they're saved together with the request outcome in one transaction. The frontend shows AI text as plain text only.

Jobs run in-process. A job still running when the server shuts down is marked `JOB_INTERRUPTED` at the next startup.

## Decisions made during Milestone 3

- **Provider calls** go through a thin client of my own (`OpenAIProvider`, using `RestClient`) behind `AIProvider`, rather than Spring AI. Adding a provider means one new class; the business services stay unchanged.
- **Retries** use a small bounded loop in `AiGateway` instead of Resilience4j. **Tests** use `FakeOpenAi`, an in-process JDK HTTP server, instead of WireMock. Both choices avoid extra dependencies and keep behaviour easy to test.
- **Interpretation and ideas come from one call**, which is cheaper and keeps the interpretation consistent with the ideas. Each request asks for 4 ideas; validation accepts 3–5.
- **Narrative idea sections** (problem, architecture, alternatives and so on) are stored as one JSONB document with a schema version. Fields used for filtering and comparison are columns, and features and stack entries have their own tables.
- **Nullable object fields** in the OpenAPI document are written as `anyOf: [$ref, null]`, so generated types are `T | null`.

## Decisions made during Milestone 4

- **Saved state travels with idea summaries.** Every idea summary (results, recent ideas, detail page) carries `saved: {status, favorite, version} | null`, so cards can show and toggle it without extra requests. The idea module reads it through a small `SavedStateLookup` interface implemented by the library, which avoids a dependency cycle between the two modules.
- **Saving is idempotent at the database level** (`INSERT … ON CONFLICT DO NOTHING` on `UNIQUE(user_id, idea_id)`), so double clicks and concurrent requests never create duplicates or errors.
- **Optimistic locking is explicit.** PATCH requires the `version` the client last saw and compares it before writing, in addition to JPA's `@Version`. The frontend runs library mutations for the same idea one after another and always sends the latest known version. On `CONFLICT_VERSION` it rolls back and reloads.
- **Deleting a history entry keeps saved ideas.** They are unlinked from the request first (`discovery_request_id` becomes null), then the request and its other ideas are deleted. Refinements of the deleted request stay in history as their own entries.
- **Alternative versions are discovery requests of mode `VARIANT`.** They reuse the job runner, polling, validation and the Discover results view. The optional instruction is stored as the request's query, and the new ideas point at the original through `parent_idea_id`. A variant run asks for 3 ideas.
- **Dashboard widgets use the existing list endpoints** (`/saved-projects`, `/ideas`, `/discovery/requests`) rather than a dedicated dashboard endpoint. Roadmap progress on active projects arrives in Milestone 5; until then the widget shows the status.
- **Notes are plain text** (at most 10,000 characters), sanitised like all other user text, and saved explicitly rather than on every keystroke.

## Decisions made during Milestone 9

- **Estimates are computed, not stored.** Open tasks (to do or in progress) are laid end to end in roadmap order at the roadmap's weekly hours, starting today (UTC), rounded up to whole days. Days are calendar days: weekly hours already account for when you work. Every change to a task updates the dates.
- **GitHub export uses one server-side token** (`GITHUB_TOKEN`), which suits a self-hosted, single-owner install. Per-user GitHub sign-in stays in the post-1.0 backlog with OAuth login.
- **Issues are remembered per task and repository** (`roadmap_task_issues`), and each one is recorded as soon as GitHub creates it. A failure part-way (rate limit, permissions) loses nothing: exporting again continues where it stopped, and never duplicates an issue.
- **Done and skipped tasks are not exported**; dependencies on already-exported tasks become `#number` links.
- **Exported text cannot ping anyone:** `@` in AI- or user-written text gets a zero-width space, so GitHub does not turn it into a mention. Markdown special characters are escaped in both exports.

## Decisions made during Milestone 7

- **Synchronous answers.** Sending a message waits for the answer (the provider's read timeout applies) instead of running a background job, which keeps the chat simple. Streaming over SSE remains a possible later improvement. The question and the answer are stored together only after the model answered, so a failed call leaves nothing half-finished and the frontend keeps the typed question for a retry.
- **Free-text calls go through `AiGateway.chat`**, with the same budget check, retries and usage accounting as structured calls. An empty answer counts as invalid output; an answer cut off at the length limit is stored with `truncated = true` and the UI says so.
- **Context per message** (`MentorContextBuilder`): the system rules, then the project (idea, MVP features, stack, architecture, roadmap progress, current phase, up to 40 tasks with the current phase first, and the task in focus), the developer profile, the rolling summary, and the most recent messages: at most 16 messages and about 24,000 characters, always starting with a question.
- **Summary folding.** Messages that fall out of that window and are not yet summarised are folded into the conversation's summary by a FAST-tier call before the answer is generated. `summarized_through` records how far the summary reaches, so each message is summarised once.
- **Concurrent sends** to the same conversation: the second one gets 409 `CONFLICT_VERSION` instead of interleaving messages.
- **Task focus.** A question can name a task of the idea's current roadmap (`taskId`); tasks of other roadmaps are rejected with 400. The link is kept on the message and cleared if the task is later deleted.
- **Markdown** is rendered with `react-markdown` and GitHub extensions, with raw HTML skipped, unsafe URLs removed, images replaced by their alt text, and links opened with `rel="noopener noreferrer nofollow"`.

## Decisions made during Milestone 6

- **Facts versus estimates.** In comparisons, difficulty, duration, hours and stack come from the ideas themselves and are not re-scored by the AI. Only the six subjective criteria (learning value, portfolio value, architecture complexity, implementation challenges, scalability potential, scope) get 1–5 scores. The rubric for every criterion (the question, and what 1 and 5 mean) is defined on the server, sent to the model, shown in the "How we score" panel, and every score cell says "estimate". For criteria such as complexity and scope, the rubric states that a higher score is not better.
- **One table for all explorations.** `project_explorations` stores the kind, the user's input and the validated result as JSON, and `exploration_ideas` links it to the ideas it covers. A comparison keeps a snapshot of the compared ideas, so it stays readable when one of them is later deleted. History is listed on every idea involved.
- **Comparisons need 2–3 ideas.** One idea has nothing to compare against; more than 3 is rejected with 400; an idea of another user returns 404 before any AI call.
- **Validation per tool.** Comparisons must assess every idea on every criterion exactly once and recommend one of them. Architecture levels must be exactly Junior, Mid and Senior, connections must join components of the same level, and the Senior level must have more components than the Junior one. Stack experiments must return the requested stacks in order and include the requested technologies. Failures get one repair attempt, as elsewhere.
- **Diagrams from data.** The Architecture Challenge returns components (with a type) and connections. The frontend lays them out in columns by type (clients, gateways, services and workers, caches and queues, data stores and external systems) and draws them as SVG. No AI-generated markup is rendered. A text list of the connections is included for screen readers.
- **Sanitising.** Every string in an exploration result is cleaned (control characters removed, length capped) in one pass over the JSON tree before it is stored. The frontend renders all of it as plain text.
- **"Adopt this stack"** starts the existing "alternative versions" flow (a `VARIANT` discovery request) with an instruction naming the stack, rather than adding a second way to create ideas.
- **Compare tray** state lives in `localStorage`, so picks survive navigation between Discover, the library and idea pages.

## Decisions made during Milestone 5

- **Time budget.** A roadmap is sized from a timeframe and weekly hours: weekend = 16 h, 1–2 weeks = 2 weeks, 1 month = 4 weeks, 2–3 months = 12 weeks, long-term = 24 weeks, times the hours per week (default 10). MVP tasks must add up to at most 1.3× the budget; the validator rejects anything larger and the model gets one repair attempt.
- **Validation** also requires all five phases exactly once, unique task keys, dependencies that point at existing tasks, no cycles, and at least one MVP development task. The same cycle check (`TaskGraph`) guards manual dependency edits.
- **Versions.** Each generation is a new `project_roadmaps` row; it becomes current only when it succeeds (a partial unique index allows one current version per idea), so a failed regeneration never hides a working roadmap. Older versions stay readable through `GET /roadmaps/{id}` but are read-only.
- **Finished work carries over.** When a new version contains a task with the same title as a DONE task of the previous version, it starts as DONE.
- **Polling uses the roadmap id** (`GET /roadmaps/{id}`) instead of a separate `/roadmap-jobs/{jobId}` resource: a roadmap version is its own job.
- **Task edits return the whole roadmap**, so the client replaces its copy (and every progress bar) in one step. Check-offs, edits and reorders are applied optimistically and rolled back on error; edits for one roadmap are sent one after another so each PATCH carries the latest task version.
- **Progress** ignores SKIPPED tasks and is weighted by effort (a finished 20-hour task counts more than a 1-hour one).
- **Planned status.** When a roadmap succeeds, the idea is saved if it wasn't yet, and moved from Idea to Planned. Projects already In progress, Completed or Archived keep their status.
- **MVP and optional tasks** are shown as two groups in each phase. Drag and drop (dnd-kit, with keyboard support) and the move buttons reorder within a group; the edit sheet moves a task to another phase.
- **Library filter fix:** the search and technology fields now write to the URL in one debounced update. Before, two timers firing back to back could overwrite each other's value.

## Decisions made during Milestone 2

- **Technologies** are one shared catalog. Each profile links to catalog entries with a relation: `KNOWN` (uses today), `PRACTICE` or `LEARN`. This one `profile_technologies` table replaces the spec's `user_skills` and `user_technology_preferences`. Names are matched by slug, so "node.js" and "Node.js" resolve to the same entry.
- **"Other" technologies** become custom catalog entries (`curated = false`). Catalog search never returns them, so one user's free text is never shown to another user. Removing custom entries that nothing references any more is planned for Milestone 8.
- **Onboarding** is required once after registration and can be skipped. Only the experience level is mandatory; every other field can stay empty, so the profile personalises recommendations without blocking exploration.
- **Response DTO fields** are marked `required` in the OpenAPI document by a customizer (`OpenApiConfig`). Fields that can be null say so (`T | null`), so the generated TypeScript types match what the API actually returns.
