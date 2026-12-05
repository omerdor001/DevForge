# DevForge — Implementation Roadmap

> The architecture and design rationale are in [PLAN.md](PLAN.md). This file is the delivery plan: what gets built in each milestone, in what order, and when each milestone counts as done.

**Ground rules (apply to every milestone)**
- The app stays **runnable** after every milestone (`docker compose up` works and `main` is green).
- Tests ship **with** the feature: unit tests, integration tests (Testcontainers + WireMock) and frontend component tests.
- No placeholder screens or mock data in features marked complete. AI features use the real provider, or show a clear "AI not configured" state.
- Each milestone ends with: tests and build passing, README updated (how to run, new environment variables), OpenAPI current, and a short summary of what was done and what remains.
- One Flyway migration per milestone (or more), and only for tables that milestone uses.

**Legend:** `[ ]` todo · Size **S** under 1 day · **M** 1–3 days · **L** 3–5 days (one developer, rough)

---

## Milestone 0: Architecture review *(this step)*
- [x] Analyse the specification and record ambiguities and assumptions (PLAN §0)
- [x] Architecture, folder structures, ERD, AI design, API contract, risks (PLAN §1–8)
- [x] **Review and approval of PLAN.md** (approved 2026-11-28; open questions in PLAN §10 still unanswered, none block M2), including answers to the open questions (PLAN §10)

**Exit:** the plan is approved, or approved with changes, which are recorded as ADRs in `docs/adr/`.

---

## Milestone 1: Foundation  `L`
**Goal:** an empty but real application. A user can register, log in, and see the app shell.

Backend
- [x] Maven Spring Boot 3.x project (Java 21): web, security, data-jpa, validation, actuator, flyway, springdoc, spring-session-jdbc  `S`
- [x] `common/`: ProblemDetail `GlobalExceptionHandler`, paging DTOs, `TextSanitizer`, JSON logging config, request-id MDC filter  `M`
- [x] `V1__baseline.sql`: `users`, `user_settings`, Spring Session tables  `S`
- [x] Security: session auth, CSRF (cookie-to-header), Argon2id, security headers, CORS closed by default  `M`
- [x] `account/`: register, login, logout, `GET /me`, `GET /auth/csrf`  `M`
- [x] Login rate limiting (Bucket4j per IP and per email)  `S`
- [x] Profiles `dev` / `prod`, every setting read from env, startup check for required secrets in prod  `S`

Frontend
- [x] Vite + React + TS, Tailwind, shadcn/ui init, ESLint + Prettier, Vitest + RTL + MSW  `S`
- [x] `api/client.ts` (credentials, CSRF header, ProblemDetail → `ApiError`), OpenAPI type generation script  `S`
- [x] Router with a protected-route guard. Login and Register pages (react-hook-form + zod)  `M`
- [x] AppShell: sidebar (Dashboard, Discover, My Projects, Saved Ideas, Profile, Settings), mobile nav, light/dark/system theme toggle  `M`
- [x] The nav routes for features from later milestones render a real "coming in a later release" empty state. They are not part of the M1 exit criteria.

Infra
- [x] `docker-compose.yml`: postgres:16, backend, frontend (Vite dev server with `/api` proxy). `.env.example`.  `S`
- [x] Dockerfiles: multi-stage backend (JRE 21 slim, non-root) and frontend (nginx for prod)  `S`
- [x] GitHub Actions CI: backend `mvn verify` (with Testcontainers), frontend `pnpm lint typecheck test build`, OpenAPI type drift check  `M`

Tests
- [x] Integration tests: register → login → `/me` → logout; duplicate email; bad credentials; request without CSRF → 403; rate limit → 429
- [x] Frontend: auth form validation, redirect of unauthenticated users

**Status: ✅ done (2026-11-28).** Deviations are listed in README "Decisions".

**Exit:** `docker compose up` → register → log in → the shell renders, and the theme setting persists. CI is green. *(MVP AC 1)*

---

## Milestone 2: Developer profiles  `M–L`
**Goal:** onboarding captures the profile, and the profile can be edited at any time.

Backend
- [x] `V2__profiles.sql`: `developer_profiles`, `technologies` (seeded catalog), `profile_technologies`  `S`
- [x] `profile/`: `GET/PUT /profile`, `GET /profile/options`, `GET /technologies?query=`. "Other" creates `curated=false` technologies (normalised, deduplicated by slug).  `M`
- [x] Set `onboarding_completed` on the first successful `PUT /profile`  `S`
- [x] `ProfileSummaryBuilder`, which produces the compact text block used by prompts later (unit-tested now)  `S`

Frontend
- [x] Onboarding wizard: Experience → Languages / Frameworks / Databases → Interests → Learning objectives → Practice / Learn technologies, duration, orientation → Review. Optional steps can be skipped.  `L`
- [x] Redirect to `/onboarding` after the first login until onboarding is complete (it can also be skipped)  `S`
- [x] Profile page reusing the wizard's editors. Technology picker with search and custom entries.  `M`
- [x] Settings page: theme, default discovery mode, change password, delete account  `M`

Tests
- [x] Validation of enums and limits; custom technology dedup; users cannot read or write another user's profile; full PUT round-trip
- [x] Wizard step navigation and skip; profile edit persists

**Status: ✅ done (2026-11-28).** Interests, objectives and orientations use small join tables (`profile_interests`, `profile_learning_objectives`, `profile_orientations`) instead of array columns.

**Exit:** a new user finishes onboarding, edits the profile later, and the data survives a restart. *(MVP AC 2)*

---

## Milestone 3: Discovery MVP  `L+` *(largest milestone, split into 3a–3c)*
**Goal:** both Search and Generate return 3–5 real, validated, persisted ideas.

### 3a: AI layer  `L`
- [x] `ai/provider`: `AIProvider`, `StructuredRequest/Result`, `OpenAIProvider` (RestClient, JSON Schema strict), `AIProviderRouter`, configuration properties  `M`
- [x] `ai/schema`: generate JSON Schema from Java records (strict-mode compatible)  `M`
- [x] `ai/prompt`: `PromptRegistry` + renderer, fail-fast on missing placeholders, version pinned in config  `S`
- [x] `ai/validation`: Bean Validation, domain rules hook, repair attempt  `M`
- [x] `AiGateway`: bounded retry with jittered backoff (a small loop instead of Resilience4j) + timeouts, per-user rate limits, daily budget, `ai_usage` recording, safe logging  `M`
- [x] "Not configured" mode → `503 AI_PROVIDER_NOT_CONFIGURED`  `S`
- [x] Provider fakes (`FakeOpenAi`, an in-process JDK HTTP server instead of WireMock): success, malformed JSON, 429/503 then success, 500 exhausting retries, refusal, truncation, slow responses

### 3b: Discovery backend  `L`
- [x] `V3__discovery.sql`: `discovery_requests`, `project_ideas`, `project_technologies`, `project_features`, `ai_usage`  `S`
- [x] Prompts `discovery.search/v1`, `discovery.generate/v1`, `discovery.refine/v1`, with the rubric, banned generic ideas and the angle-shuffling mechanism  `M`
- [x] `ProjectSearchService` (query + filters + profile), `ProjectIdeaService` (wizard, surprise, refine)  `M`
- [x] Async job runner: bounded executor, status transitions, a cap of 2 concurrent jobs per user, stale-job recovery on startup  `M`
- [x] Distinctness check and other domain validation; technology normalisation into the catalog  `M`
- [x] Endpoints: `POST /discovery/search|generate|surprise`, `POST /discovery/requests/{id}/refine`, `GET /discovery/requests/{id}`, `GET /discovery/suggestions`, `GET /ideas/{id}`  `M`

### 3c: Discovery frontend  `L`
- [x] Discover page with Search | Generate tabs (synced to the URL)  `S`
- [x] Search: prominent input, suggestion chips, filters panel (difficulty, stack, category, duration, type, AI or API required, portfolio, real-world, solo/team), Search, Surprise Me, Clear  `M`
- [x] Generation progress (`aria-live`), error state with retry, "AI not configured" state  `S`
- [x] Results: "Interpreted as…" chips, assumptions banner, ranked `ProjectCard`s (title, summary, difficulty, duration, main technologies, match explanation, View Details, Save — Save is enabled in M4)  `M`
- [x] Refine input under the results (creates a child request)  `S`
- [x] Generator wizard: difficulty, duration, project type, technology preference, complexity, additional preferences, free text. Steps are skippable.  `M`
- [x] Project detail page with all 17 idea sections (§6), in readable sections with a table of contents  `M`

Tests
- [x] Unit: prompt rendering, schema generation, validator rules (count, distinctness, difficulty rationale), sanitiser
- [x] Integration (WireMock): full search job → ideas persisted; malformed → repair → success; repair fails → `FAILED` with no ideas saved; 429 → `RATE_LIMITED`; other users' requests → 404
- [x] Frontend: mode switching, filters merged into the request, polling until done, card rendering
- [ ] Manual: run the prompt evaluation set (≈20 queries) and record the quality checklist in `docs/prompt-evals/v1.md` (**open:** needs a real `OPENAI_API_KEY`)

**Status: ✅ done (2026-11-28)**, except the manual prompt evaluation, which needs a real API key. "Save" on cards and the detail page is visible but disabled until Milestone 4.

**Exit:** with a real key, a natural-language search and a wizard run each return 3–5 distinct ideas showing difficulty, duration, stack, features and match explanation, and the detail view opens. *(MVP AC 3–8)*

---

## Milestone 4: Project management  `M–L`
**Goal:** save, organise and revisit ideas and past discoveries.

Backend
- [x] `V4__library.sql`: `saved_projects` (plus `discovery_requests.parent_idea_id` and the `VARIANT` mode)  `S`
- [x] `library/`: save/unsave (idempotent), PATCH status/favorite/notes with optimistic locking, filtered and paginated list (status, favorite, difficulty, technology, text query over title and summary)  `M`
- [x] History: `GET /discovery/requests` (paginated, mode filter), `DELETE /discovery/requests/{id}`, `GET /ideas?recent=true`, `DELETE /ideas/{id}`  `M`
- [x] Idea variants: `POST /ideas/{id}/variants` (a discovery request with `parentIdeaId`)  `S`

Frontend
- [x] Save/Unsave and favorite on cards and the detail page (optimistic updates)  `S`
- [x] Saved Ideas page and My Projects page (status-based views), with search, filters, status dropdown and notes editor  `M`
- [x] History drawer on Discover: reopen a past search or generation and continue refining  `M`
- [x] Dashboard: recent ideas, favorites, active projects with progress (filled in M5), recent searches, empty states for new users  `M`
- [x] Delete with confirmation; "Generate alternative versions" action  `S`

Tests
- [x] Save idempotency, version conflict → 409, filter combinations, ownership on every endpoint, cascade on delete
- [x] Frontend: optimistic rollback, filters, empty states

**Status: ✅ done (2026-11-28).** See README "Decisions made during Milestone 4". Roadmap progress on dashboard cards is filled in by M5.

**Exit:** a user saves an idea, sets status, favorite and notes, finds it again with filters, and reopens a previous search. *(MVP AC 9)*

---

## Milestone 5: AI roadmaps  `L`  → **MVP complete**
**Goal:** generate a realistic, phased roadmap for an idea and track progress.

Backend
- [x] `V5__roadmaps.sql`: `project_roadmaps`, `roadmap_phases`, `roadmap_tasks`, `task_dependencies`  `S`
- [x] Prompt `roadmap.generate/v1` (plus `roadmap.refine/v1`): the 5 phases from §8, task fields, MVP vs optional, effort budget tied to the timeframe  `M`
- [x] `RoadmapService` + `RoadmapWorker`: async generation, validation (dependencies resolve, no cycles, effort within budget, every phase present), persistence as a new version, `is_current` switch, regenerate or refine  `L`
- [x] Task management (`RoadmapTaskService`): PATCH (status sets `completed_at`), add custom task, delete, reorder and move between phases (transactional reindexing), dependency edit with cycle detection  `M`
- [x] Progress calculation (tasks, MVP tasks, effort) and progress on library and dashboard DTOs  `S`
- [x] Saving the first roadmap moves a saved project from `IDEA` to `PLANNED`, if it is still in `IDEA` (and saves the idea if needed)  `S`

Frontend
- [x] Roadmap view: phases (columns on wide screens, stacked otherwise), MVP and optional sections, priority and effort badges, dependency hints  `L`
- [x] Task check-off, edit side sheet, add custom task, drag-and-drop reorder (dnd-kit) with keyboard alternatives  `M`
- [x] Progress bars (phase and overall), regenerate/refine dialog with a warning that the current roadmap is kept as a previous version  `M`
- [x] Dashboard "Continue working" on active roadmaps  `S`

Tests
- [x] Validator: cycles, dangling dependencies, missing phases, over-budget effort → repair; reorder correctness; optimistic locking; ownership
- [x] Frontend: toggle task, reorder, progress updates

**Status: ✅ implemented (2026-12-04).** See README "Decisions made during Milestone 5". The end-to-end acceptance checklist below still needs a run with a real `OPENAI_API_KEY`, and `v0.1.0` can be tagged once the project is in git.

**MVP acceptance checklist (run it end to end on a clean `docker compose up`)**
- [ ] 1 Register and log in · [ ] 2 Create and edit profile · [ ] 3 Open Discover · [ ] 4 NL search · [ ] 5 Guided generator
- [ ] 6 3–5 distinct relevant ideas · [ ] 7 Difficulty, duration, stack, features and match shown · [ ] 8 Detail view
- [ ] 9 Save and revisit · [ ] 10 Generate roadmap · [ ] 11 Track task completion · [ ] 12 All data persisted in PostgreSQL

**Exit:** all 12 criteria pass, and README has a "Run the MVP" guide. Tag `v0.1.0`.

---

## Milestone 6: Comparison and learning  `L`
**Goal:** help users choose and learn through structured comparisons.

- [x] `V6__explorations.sql`: `project_explorations` (plus `exploration_ideas`)  `S`
- [x] Compare (2–3 ideas): prompt `explore.compare/v1` covering the 9 dimensions from §11 (3 as facts from the ideas, 6 as rubric scores). Scores are shown with a **rubric for each criterion** and labelled as estimates. The AI recommendation draws on the profile's goals.  `M`
- [x] Compare UI: select ideas via a compare tray on cards (max 3), side-by-side table, an expandable "How we score" panel, the recommendation  `M`
- [x] Architecture Challenge: prompt `explore.architecture/v1` with Junior, Mid and Senior versions (components, technologies, data flow, trade-offs, complexity, operations, when it fits). Tabbed UI with a simple component diagram rendered from structured nodes and edges (no AI-generated HTML or SVG).  `L`
- [x] Tech Stack Experimenter: prompt `explore.stack/v1`. The user picks 2–3 stacks or accepts suggestions and gets a trade-off comparison across the 7 dimensions from §14, with the user's skills taken into account. Option to "Adopt this stack" as a new idea variant.  `M`
- [x] Exploration history on the idea detail page  `S`
- [x] Tests: validation per schema, ownership, comparing more than 3 ideas → 400, mixing in another user's idea → 404

**Status: ✅ done (2026-12-04).** See README "Decisions made during Milestone 6".

**Exit:** all three tools work end to end with persisted, reopenable results.

---

## Milestone 7: AI Project Mentor  `L`
**Goal:** a project-aware mentor that guides rather than dumping code.

- [x] `V7__mentor.sql`: `mentor_conversations`, `mentor_messages`  `S`
- [x] Prompt `mentor.chat/v1` (`mentor/v1.system`, `v1.context`, `v1.summarize`): explain, review decisions, break down tasks, suggest tests and edge cases, help debug from the context the user gives, respect the stack and roadmap, avoid scope creep, prefer guidance over large code blocks  `M`
- [x] `MentorContextBuilder`: idea + stack + roadmap progress + rolling summary + last N turns within a token budget. Summarisation on the FAST tier.  `M`
- [x] Endpoints: conversations CRUD, cursor-paginated messages, send message (rate-limited, 8k character limit)  `M`
- [x] Mentor page (`/ideas/:id/mentor`), linked from the idea and roadmap pages: conversation list, message list with sanitised Markdown and code blocks, composer, quick actions ("Break it down", "Suggest tests" launched from a task)  `L`
- [ ] *Stretch:* SSE streaming of responses (not done; answers are synchronous)
- [x] Tests: context builder truncation, summary folding, ownership, rate limit, Markdown sanitisation (XSS payloads rendered inert)

**Status: ✅ done (2026-12-04)**, without the SSE stretch goal. See README "Decisions made during Milestone 7".

**Exit:** a user holds a multi-turn conversation tied to a project, and the answers reflect the project's roadmap state.

---

## Milestone 8: Quality and deployment  `L`
**Goal:** production readiness.

- [x] Coverage: JaCoCo merges unit and integration coverage; `verify` fails below 80% lines for service (`*.application`) and AI/validation packages or 85% overall (currently 93–100% per service package). CI publishes the report and a per-package summary.
- [x] Playwright smoke suite (auth → discover → save → roadmap → task progress, plus sign-in guard) against Compose in CI with WireMock'd AI (`e2e/`, `docker-compose.e2e.yml`)
- [x] Security review: [ASVS L1 checklist](docs/security/asvs-l1-checklist.md) with an ownership audit of every endpoint, Dependabot (Maven, npm, Actions, Docker), `npm audit` in CI, CSP and header tuning, rate-limit review, security-event logging. OWASP Dependency-Check and GitHub secret scanning are owner actions listed in the checklist.
- [x] Performance: N+1 audit (`QueryCountIT`, Hibernate statistics), route code-splitting (entry chunk 1,016 kB → 538 kB), gzip bundle budget in CI
- [x] Performance: indexes checked with `EXPLAIN` on production-sized data ([review](docs/performance/explain-review.md), `scripts/perf`): reads already indexed; three missing foreign-key indexes added (V9), turning a 39 s account deletion into 1 s and a 278 s housekeeping purge into 3 s; housekeeping deletes in batches
- [x] Observability: Actuator liveness/readiness, Micrometer AI metrics (latency, tokens, estimated cost by operation, model and outcome), opt-in Prometheus endpoint
- [x] Email: verification and password reset through a pluggable mail sender (SMTP when `SMTP_HOST` is set, log fallback in development); hashed single-use tokens, no account enumeration, reset signs out every session; SPA pages for verify, forgot and reset plus an unverified-address banner
- [x] CI/CD: CI on every branch; release workflow pushes images to GHCR and creates a GitHub release on `v*` tags; Flyway runs at startup with a documented backup-and-restore rollback
- [x] `docker-compose.prod.yml`, `application-prod.yml`, [deployment guide](docs/deployment.md) (TLS via Caddy or nginx, Postgres backups and restore, upgrades, operations)
- [x] Housekeeping job: unused custom technologies daily; unsaved ideas after `UNSAVED_IDEA_RETENTION` (off by default until the retention question in PLAN §10 is decided); expired sessions by Spring Session's own cleanup

**Status: in progress.** Remaining: the owner actions in the security checklist (including an SMTP provider) and the `v1.0.0` tag.

**Exit:** tagged release `v1.0.0` deployable from the docs alone. Security checklist signed off.

---

## Milestone 9: Roadmap export  `M`

**Goal:** take a roadmap out of DevForge, and know when it will be done.

- Calendar estimates: an estimated finish date for every open task, each phase and the roadmap, from the weekly hours. Updated on every task change.
- Markdown export: a downloadable checklist with progress, dates, dependencies and acceptance criteria.
- GitHub Issues export: one issue per open task through the GitHub API (`GITHUB_TOKEN`), with labels and `#` dependency links. Re-running creates only missing issues, so it is safe after a failure. Mentions are neutralised.

**Exit:** estimates on the roadmap page; both exports covered by unit, integration (fake GitHub server) and UI tests.

**Status: done** (2026-12-05).

---

## Post-1.0 backlog (not committed)
- GitHub OAuth login; personal API tokens for CLI use
- Additional AI providers (Anthropic, Gemini) through `AIProvider`; per-operation provider routing
- SSE streaming for discovery and mentor; Redis for rate limiting and caching when running multiple instances
- Team projects and sharing (would need a proper collaboration model)
- Community gallery of anonymised public ideas

---

## Dependency graph

```
M0 ─► M1 ─► M2 ─► M3 ─► M4 ─► M5 ══► (MVP v0.1.0)
                    │           └──► M6
                    │           └──► M7 (needs roadmap context)
                    └──── AI layer reused by M5, M6, M7
M8 runs last, though CI, security basics and tests are built in from M1.
M9 (export) builds on M5's roadmaps.
```
