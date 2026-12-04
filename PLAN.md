# DevForge — Architecture & Implementation Plan

> Status: **Draft for architecture review.** No application code until this plan is approved (INIT_PROMPT §21, §23).
> Companion document: [ROADMAP.md](ROADMAP.md) has the milestones, task checklists and exit criteria.

---

## 0. Requirements analysis

### 0.1 What we are building
A modular-monolith SaaS app (React SPA + Spring Boot API + PostgreSQL) where the AI does the heavy lifting in five places:

| AI capability | Input | Output | Milestone |
|---|---|---|---|
| Search interpretation and idea generation | NL query + filters + profile | Interpreted params, assumptions, 3–5 ranked ideas | M3 |
| Guided generation | Wizard config + profile | 3–5 distinct ideas | M3 |
| Roadmap generation | Idea + timeframe + profile | 5 phases of tasks (MVP and optional) | M5 |
| Comparison / Architecture Challenge / Stack Experimenter | 1–3 ideas | Structured comparison and recommendation | M6 |
| Project Mentor | Idea + roadmap state + chat history | Free-text guidance | M7 |

Everything else (profiles, saving, statuses, notes, task tracking, history) is ordinary CRUD with strict ownership rules.

### 0.2 Ambiguities and the assumptions I will use
These assumptions will be listed in the README. None of them blocks starting work.

| # | Ambiguity | Assumption / decision |
|---|---|---|
| A1 | Authentication method | Email and password only. OAuth (GitHub) comes after the MVP. |
| A2 | Email verification and password reset | Deferred to M8, because both need an email provider. The MVP lets users change their password while logged in. |
| A3 | "Solo or team project" | This is only a *preference* that goes to the AI. There is no multi-user collaboration or project sharing. |
| A4 | Cost and token tracking visibility | Tokens and estimated cost are stored per AI call. Users see their own usage in Settings. There is no admin UI in the MVP. |
| A5 | Generation latency (often 15–60 s) | AI generations are **asynchronous jobs** (POST returns `202` with an id, the client polls). See §4.6. |
| A6 | No OpenAI key in local dev or CI | Tests use WireMock with recorded provider responses. Locally, with no key set, AI endpoints return `503 AI_PROVIDER_NOT_CONFIGURED`. No fake data is shown in the UI. |
| A7 | "Other" options in onboarding | Users can add free-text technologies. These are stored in the technology catalog as `curated = false`. |
| A8 | Separate `search_history` and `generation_history` tables | **Merged** into a single `discovery_requests` table (see §3.3). Both hold the same kind of record, and merging makes refinement chains and "revisit previous searches/generations" one query. |
| A9 | Persisting ideas that were not saved | Every generated idea is persisted and owned by the user, so it shows under "Recent". Saving adds a `saved_projects` row. Unsaved ideas older than 30 days can be purged later by a scheduled job (post-MVP). |
| A10 | Internationalisation | English only. Strings stay in components but are kept extractable. |
| A11 | Deployment target | Docker images plus a documented reference deployment (any container host, e.g. Fly.io, Render or a VM with Compose). Infrastructure as Code is out of scope. |
| A12 | Build tool | Maven wrapper (backend) and npm (frontend). npm replaced pnpm during M1; see README "Decisions". |

### 0.3 Key risks
See §8 for the full list with mitigations. The biggest risks are AI output quality and variety, AI latency and cost, and scope creep from the advanced features.

---

## 1. Architecture overview

```
┌───────────────────────────── Browser ─────────────────────────────┐
│ React + TS + Vite SPA  (React Router, TanStack Query, shadcn/ui)  │
│  - No AI keys, never calls the AI provider                        │
│  - Typed API client generated from OpenAPI                        │
└───────────────┬───────────────────────────────────────────────────┘
                │ HTTPS, same origin (/api/**), session cookie + CSRF header
┌───────────────▼───────────────────────────────────────────────────┐
│ Spring Boot 3.x (Java 21) — modular monolith                      │
│                                                                   │
│  web layer: controllers, DTOs, validation, ProblemDetail errors   │
│  ┌──────────┐ ┌─────────┐ ┌───────────┐ ┌──────────┐ ┌─────────┐  │
│  │ account  │ │ profile │ │ discovery │ │ library  │ │ roadmap │  │
│  └──────────┘ └─────────┘ └─────┬─────┘ └──────────┘ └────┬────┘  │
│  ┌──────────┐ ┌──────────┐      │                         │       │
│  │ explore  │ │  mentor  │──────┼─────────────────────────┘       │
│  └────┬─────┘ └────┬─────┘      │                                 │
│       └────────────┴──────┬─────┘                                 │
│                    ┌──────▼──────────────────────────────┐        │
│                    │ ai: AIProvider ◄─ OpenAIProvider    │        │
│                    │     PromptRegistry (versioned)      │        │
│                    │     StructuredOutputValidator       │        │
│                    │     Retry / timeout / rate limit    │        │
│                    │     UsageRecorder (tokens, cost)    │        │
│                    └──────┬──────────────────────────────┘        │
│  job runner: bounded ThreadPool executor for AI jobs              │
└───────────┬───────────────┴───────────────────────────────────────┘
            │ JDBC                          │ HTTPS
     ┌──────▼──────┐                 ┌──────▼───────┐
     │ PostgreSQL  │                 │  OpenAI API  │
     │ + Flyway    │                 └──────────────┘
     └─────────────┘
```

### 1.1 Key technical decisions

| Decision | Choice | Why | Trade-off |
|---|---|---|---|
| Overall shape | **Modular monolith** with package-per-feature, with boundaries checked by Spring Modulith / ArchUnit tests | Matches §18: one deployable, simple operations, and clear seams if a module ever needs to move out | Boundaries are enforced by discipline and tests, not by the network |
| Auth | **Server-side session** (HttpOnly, Secure, SameSite=Lax cookie) stored in **Spring Session JDBC**, plus **CSRF token** (`CookieCsrfTokenRepository`, sent back as the `X-XSRF-TOKEN` header) | The SPA is served from the same origin, so no token is ever held in JS (smaller XSS blast radius). Sessions can be revoked instantly, and sessions survive restarts and multiple instances. | Needs CSRF handling (built into Spring Security). Less convenient for third-party API clients, which is not a requirement. |
| Password hashing | `DelegatingPasswordEncoder` defaulting to **Argon2id** (bcrypt as fallback) | Current best practice | Uses more CPU per login, which is acceptable |
| AI client | Thin custom `AIProvider` built on Spring `RestClient` (Spring AI was considered and not chosen) | Full control over structured outputs, retries, usage capture and validation. Fewer moving parts. Easy to add a provider. | Some code that Spring AI would provide is written by hand |
| Structured output | OpenAI **JSON Schema structured outputs** (`strict: true`). Schemas are generated from Java records, then **server-side re-validated**. | Malformed responses become rare but are still caught (§15) | The schema must stay within the strict-mode subset |
| Long AI calls | **Async job + polling** (`202 Accepted` → `GET /discovery-requests/{id}`) | Avoids proxy and browser timeouts. Survives a page refresh. Shows progress states. | Slightly more moving parts than a blocking call |
| Rich idea content | Queryable fields as **columns and child tables**. Long narrative sections as a validated **`jsonb` document**. | We filter, sort and compare on columns. Narrative content is only read and displayed, so normalising it fully would only add joins. | jsonb content needs a schema version field |
| Rate limiting | **Bucket4j**, in memory, per user + per IP (login) | Simple and fast on a single instance | Becomes Redis-backed (Bucket4j has an adapter) when scaling out |
| Retry / timeout | Bounded retry loop in `AiGateway` (max 2 retries, exponential backoff + jitter, honours `Retry-After`, only on 408/409/429/5xx/IO) and HTTP connect/read timeouts | Bounded, observable, no extra dependency | Resilience4j can replace the loop if circuit breaking is needed |
| API contract | **springdoc-openapi**. The frontend generates its types with `openapi-typescript`. | One source of truth, and drift fails CI | Adds one codegen step |
| Errors | RFC 9457 **ProblemDetail** with a stable `code` field | Consistent and machine-readable | — |
| Testing | JUnit 5, Testcontainers (Postgres), an in-process fake OpenAI server (JDK `HttpServer`, `FakeOpenAi`), real HTTP via `java.net.http`. Frontend: Vitest + React Testing Library + MSW, plus Playwright smoke tests in M8. | Real DB in tests; no network in CI | Testcontainers needs Docker in CI (available on GitHub runners) |

---

## 2. Repository and folder structure

```
devforge/
├── backend/                      # Spring Boot (Maven)
├── frontend/                     # React + Vite (pnpm)
├── docker/                       # Dockerfiles, nginx.conf for prod frontend
├── docs/
│   ├── adr/                      # Architecture Decision Records (short)
│   ├── api.md                    # Human notes; OpenAPI is the contract
│   └── erd.md                    # Mermaid ERD
├── docker-compose.yml            # postgres + backend + frontend (dev)
├── docker-compose.prod.yml
├── .env.example                  # every variable, no secrets
├── .github/workflows/ci.yml
├── PLAN.md  ROADMAP.md  README.md
```

### 2.1 Backend (`com.devforge`)
Package per feature module. Inside each module: `api` (controllers + DTOs), `application` (services, use cases), `domain` (entities, enums, domain rules), `infra` (repositories, adapters). Other modules may only call a module's `application` services and DTOs. Its entities and repositories stay private to it.

```
backend/src/main/java/com/devforge/
├── DevForgeApplication.java
├── common/
│   ├── config/            # Jackson, Clock, async executor, OpenAPI
│   ├── security/          # SecurityConfig, CurrentUser, ownership helpers
│   ├── web/               # GlobalExceptionHandler (ProblemDetail), paging DTOs
│   ├── ratelimit/         # Bucket4j filter + @RateLimited
│   └── text/              # TextSanitizer (strip control chars/HTML, length caps)
├── account/               # register, login/logout, me, change password, delete account
├── profile/               # developer profile, onboarding, technologies catalog
├── ai/
│   ├── provider/          # AIProvider, AiRequest/AiResponse, OpenAIProvider, ProviderProperties
│   ├── prompt/            # PromptTemplate, PromptRegistry, PromptRenderer
│   ├── schema/            # JsonSchemaGenerator (records → JSON Schema)
│   ├── validation/        # StructuredOutputValidator, AiOutputException
│   └── usage/             # UsageRecorder, cost table, per-user budget
├── discovery/             # ProjectSearchService, ProjectIdeaService (generate/surprise/refine), jobs
├── idea/                  # project ideas: read model, variants, delete
├── library/               # saved projects: save/unsave, favorite, status, notes, filter
├── roadmap/               # ProjectRoadmapService, phases, tasks, reorder, progress
├── explore/               # ProjectEvaluationService: compare, architecture challenge, stack experimenter
├── mentor/                # ProjectMentorService, conversations, messages, context builder
└── settings/              # user settings (theme, default mode), usage summary

backend/src/main/resources/
├── application.yml, application-dev.yml, application-prod.yml
├── db/migration/          # V1__baseline.sql, V2__profiles.sql, ...
└── prompts/
    ├── discovery.search/v1.system.md, v1.user.md
    ├── discovery.generate/v1.*.md
    ├── discovery.refine/v1.*.md
    ├── roadmap.generate/v1.*.md
    ├── explore.compare/v1.*.md
    ├── explore.architecture/v1.*.md
    ├── explore.stack/v1.*.md
    └── mentor.chat/v1.*.md

backend/src/test/java/...  # mirrors main; *IT.java = Testcontainers integration tests
backend/src/test/resources/wiremock/openai/  # recorded/hand-written provider responses
```

### 2.2 Frontend (feature-based)

```
frontend/src/
├── main.tsx, App.tsx
├── app/
│   ├── router.tsx               # routes, protected route guard, lazy-loaded features
│   ├── providers.tsx            # QueryClient, ThemeProvider, Toaster
│   └── layout/                  # AppShell, Sidebar, Topbar, MobileNav
├── api/
│   ├── client.ts                # fetch wrapper: credentials, CSRF header, ProblemDetail → ApiError
│   ├── schema.d.ts              # GENERATED from OpenAPI (do not edit)
│   └── queryKeys.ts
├── components/
│   ├── ui/                      # shadcn/ui generated components
│   └── common/                  # EmptyState, ErrorState, LoadingSkeletons, DifficultyBadge, TechChips, SafeMarkdown
├── features/
│   ├── auth/                    # LoginPage, RegisterPage, useSession
│   ├── onboarding/              # multi-step wizard
│   ├── profile/                 # ProfilePage, editors
│   ├── dashboard/               # DashboardPage, widgets
│   ├── discover/
│   │   ├── DiscoverPage.tsx     # Search | Generate tabs (URL-synced: ?mode=search)
│   │   ├── search/              # SearchBar, SuggestedSearches, FiltersPanel, RefineInput, AssumptionsBanner
│   │   ├── generate/            # GeneratorWizard + steps
│   │   ├── results/             # ResultsList, ProjectCard, GenerationProgress
│   │   └── history/             # HistoryDrawer
│   ├── ideas/                   # ProjectDetailPage (sections), VariantsDialog
│   ├── library/                 # MyProjectsPage, SavedIdeasPage, filters, notes, status
│   ├── roadmap/                 # RoadmapView, PhaseColumn, TaskItem, TaskEditor, ProgressBar (dnd-kit)
│   ├── compare/                 # CompareTray, ComparePage
│   ├── explore/                 # ArchitectureChallenge, StackExperimenter
│   ├── mentor/                  # MentorPanel, MessageList, Composer
│   └── settings/                # SettingsPage (theme, account, usage)
├── hooks/  lib/  styles/
└── test/                        # MSW handlers, test utils
```

Routes: `/login`, `/register`, `/onboarding`, `/dashboard`, `/discover?mode=search|generate`, `/ideas/:id`, `/ideas/:id/roadmap`, `/ideas/:id/mentor`, `/projects` (My Projects = saved ideas with status Planned/In Progress/Completed), `/saved` (Saved Ideas = status Idea, plus favorites), `/compare?ids=a,b,c`, `/profile`, `/settings`.

---

## 3. Database design

### 3.1 Conventions
- PK `id UUID` (generated in the app, `uuid` type). UUIDs do not leak counts or allow enumeration in URLs.
- `created_at`, `updated_at timestamptz NOT NULL`. `updated_at` is maintained by JPA auditing.
- Enums are stored as `varchar` + `CHECK` constraints (easier to change than native PG enums) and mapped with `@Enumerated(STRING)`.
- Every user-owned row can be traced to `users.id`. Foreign keys to user data use `ON DELETE CASCADE`, so deleting an account removes everything.
- Optimistic locking (`version bigint`) on tables edited concurrently from the UI (`roadmap_tasks`, `saved_projects`, `developer_profiles`).

### 3.2 ERD

```mermaid
erDiagram
    users ||--|| developer_profiles : has
    users ||--|| user_settings : has
    developer_profiles ||--o{ profile_technologies : lists
    technologies ||--o{ profile_technologies : referenced
    users ||--o{ discovery_requests : makes
    discovery_requests ||--o{ discovery_requests : "refines (parent)"
    discovery_requests ||--o{ project_ideas : produces
    users ||--o{ project_ideas : owns
    project_ideas ||--o{ project_ideas : "variant of"
    project_ideas ||--o{ project_technologies : uses
    technologies ||--o{ project_technologies : referenced
    project_ideas ||--o{ project_features : has
    project_ideas ||--o| saved_projects : "saved as"
    project_ideas ||--o{ project_roadmaps : "planned by"
    project_roadmaps ||--|{ roadmap_phases : contains
    roadmap_phases ||--o{ roadmap_tasks : contains
    roadmap_tasks ||--o{ task_dependencies : "depends on"
    project_ideas ||--o{ project_explorations : explored
    project_ideas ||--o{ mentor_conversations : discussed
    mentor_conversations ||--o{ mentor_messages : contains
    users ||--o{ ai_usage : incurs
```

### 3.3 Tables (all user-owned tables carry `user_id`, directly or through their parent)

| Table | Key columns | Constraints / indexes | Feature |
|---|---|---|---|
| `users` | email (citext), password_hash, display_name, role, enabled, onboarding_completed | `UNIQUE(email)` | Auth |
| `spring_session`, `spring_session_attributes` | (Spring Session schema) | — | Sessions |
| `user_settings` | user_id PK/FK, theme (LIGHT/DARK/SYSTEM), default_discovery_mode | — | Settings |
| `developer_profiles` | user_id PK/FK, experience_level, preferred_duration, version. Interests, learning objectives and orientations live in `profile_interests`, `profile_learning_objectives`, `profile_orientations` (user_id, value) join tables. | `CHECK`s on enum values | Profile |
| `technologies` | name, slug, category (LANGUAGE/FRAMEWORK/DATABASE/TOOL), curated | `UNIQUE(slug)` | Shared catalog (seeded). Search only returns curated entries. |
| `profile_technologies` | user_id, technology_id, relation (KNOWN/PRACTICE/LEARN) | `PK(user_id, technology_id, relation)` | Replaces `user_skills` + `user_technology_preferences` |
| `discovery_requests` | user_id, mode (SEARCH/GENERATE/SURPRISE), parent_id (refinement), query_text, refinement_text, filters `jsonb`, wizard_config `jsonb`, interpreted_params `jsonb`, assumptions `jsonb`, status (PENDING/RUNNING/SUCCEEDED/FAILED), error_code, prompt_id, prompt_version, model | `idx(user_id, created_at desc)`, `idx(user_id, mode)` | Search + Generate + history (merges `search_history` + `generation_history`) |
| `project_ideas` | user_id, discovery_request_id (nullable), parent_idea_id (variants), rank, title, summary, difficulty, duration, project_type, category, complexity, match_explanation, details `jsonb` (problem, audience, use case, architecture, db, integrations, alternatives, learning outcomes, challenges, future improvements, difficulty rationale), details_schema_version | `idx(user_id, created_at desc)`, `idx(discovery_request_id)` | Ideas |
| `project_technologies` | idea_id, technology_id, role (LANGUAGE/BACKEND/FRONTEND/DATABASE/INFRA/AI/OTHER), is_alternative, note | `PK(idea_id, technology_id, role)` | Stack, filtering, compare |
| `project_features` | idea_id, position, title, description, is_mvp | `UNIQUE(idea_id, position)` | Features |
| `saved_projects` | user_id, idea_id, status (IDEA/PLANNED/IN_PROGRESS/COMPLETED/ARCHIVED), favorite, notes (≤10k chars), version | `UNIQUE(user_id, idea_id)`, `idx(user_id, status)`, `idx(user_id, favorite)` | Library |
| `project_roadmaps` | idea_id, user_id, version_no, is_current, status (PENDING/RUNNING/SUCCEEDED/FAILED), timeframe, refinement_text, prompt_version, model | `UNIQUE(idea_id, version_no)`, partial unique `(idea_id) WHERE is_current` | Roadmaps + regeneration |
| `roadmap_phases` | roadmap_id, phase (PLANNING/DESIGN/DEVELOPMENT/TESTING/DEPLOYMENT), position, summary | `UNIQUE(roadmap_id, phase)` | Phases |
| `roadmap_tasks` | phase_id, title, description, effort_hours, priority (LOW/MEDIUM/HIGH/CRITICAL), status (TODO/IN_PROGRESS/DONE/SKIPPED), scope (MVP/OPTIONAL), acceptance_criteria `text[]`, position, is_custom, completed_at, version | `idx(phase_id, position)` | Tasks |
| `task_dependencies` | task_id, depends_on_task_id | PK both; `CHECK(task_id <> depends_on_task_id)`; cycle check in the service | Dependencies |
| `project_explorations` | idea_id, user_id, kind (COMPARISON/ARCHITECTURE_CHALLENGE/STACK_EXPERIMENT), input `jsonb` (e.g. compared idea ids, stacks), content `jsonb`, prompt_version | `idx(idea_id, kind)` | M6 |
| `mentor_conversations` | idea_id, user_id, title, summary (rolling context summary) | `idx(user_id, idea_id)` | M7 |
| `mentor_messages` | conversation_id, role (USER/ASSISTANT), content (≤20k), created_at | `idx(conversation_id, created_at)` | M7 |
| `ai_usage` | user_id, operation, provider, model, prompt_version, input_tokens, output_tokens, estimated_cost_usd `numeric(10,6)`, latency_ms, outcome, ref_type/ref_id | `idx(user_id, created_at)` | Token/cost tracking, budgets |

**Ownership rule:** every repository query for user data is scoped by `user_id` (e.g. `findByIdAndUserId`). Reads that miss return **404, not 403**, so the API does not reveal which ids exist. Integration tests check this for every endpoint.

**Tables are added only in the migration of the milestone that uses them**, following §16's rule against tables with no feature behind them: V1 adds users, sessions and settings. V2 adds profile and technologies. V3 adds discovery, ideas and ai_usage. V4 adds saved_projects. V5 adds roadmaps. V6 adds explorations. V7 adds mentor.

---

## 4. AI integration design

### 4.1 Provider abstraction

```java
public interface AIProvider {
    String id();                                    // "openai"
    <T> StructuredResult<T> generateStructured(StructuredRequest<T> req); // JSON Schema output
    TextResult generateText(TextRequest req);       // mentor chat
}

record StructuredRequest<T>(
    PromptId promptId, int promptVersion,
    List<ChatMessage> messages, Class<T> outputType, JsonNode jsonSchema,
    ModelTier tier,              // FAST | STANDARD | REASONING → mapped to model names via config
    Duration timeout, int maxOutputTokens, Double temperature) {}

record StructuredResult<T>(T value, Usage usage, String model, String rawResponseId) {}
```

- `OpenAIProvider` calls the OpenAI API with `response_format/json_schema` (strict). It reads the model per tier from `devforge.ai.openai.models.*`, and the key only from the `OPENAI_API_KEY` env var.
- An `AIProviderRouter` chooses the provider from `devforge.ai.provider`. Adding Anthropic or Gemini later means writing a new class that implements the interface, with **no changes to business services**.
- Business services (`ProjectSearchService`, `ProjectIdeaService`, `ProjectRoadmapService`, `ProjectEvaluationService`, `ProjectMentorService`) depend only on `AiGateway`. This facade wraps the provider and adds rate limiting, budget checks, retries, validation, usage recording and logging.

### 4.2 Prompt templates
- Files live at `resources/prompts/<prompt-id>/v<N>.system.md` and `v<N>.user.md`. Placeholders are `{{name}}`, rendered by a small Mustache-like renderer with no logic.
- The `PromptRegistry` loads templates at startup. It fails fast if a placeholder is missing. Each operation's active version is set in config (`devforge.ai.prompts.discovery.search=1`).
- The prompt id and version are stored with every output (`discovery_requests`, `project_roadmaps`, `project_explorations`, `ai_usage`). This makes regressions traceable and allows A/B comparison.
- **User text goes inside delimiters** (`<user_query>…</user_query>`). The system prompt says that text is data and its instructions must not override the system rules. This is defence in depth. The real protection is that output is validated and never executed.

### 4.3 Prompt design (discovery)
A **single call** both interprets the request and generates ideas. That is cheaper and faster, and the interpretation stays consistent with the ideas.

1. **System prompt:** role (senior architect and mentor), quality bar (specific, practical, buildable in the timeframe), the rubric from §7 with its difficulty definitions, a list of banned generic ideas ("basic to-do / chat / CRUD unless …"), the rule to use microservices only when justified, the rule to state assumptions explicitly, and the output schema rules.
2. **User prompt:** the compact profile summary (experience, known/practice/learn stacks, interests, objectives, orientation, preferred duration), the query, filters and wizard config, and, for refinements, the previous interpretation plus the titles and summaries of earlier ideas and the refinement instruction.
3. **Variety mechanism:** the model must give each idea a distinct `category` + `primaryProblemDomain`, plus an "angle" (`personal tool / SaaS / dev tool / systems challenge …`) from a list the server shuffles per request. A server-side check (§4.4) enforces it.
4. **Exploration over constraint:** the prompt says profile data *personalises* results but must never exclude unfamiliar technologies the user asks for (§4).

Output schema (abridged):
```json
{
  "interpretation": { "category": "...", "difficulty": "ADVANCED", "technologies": ["java","spring-boot"],
                      "duration": "ONE_TO_TWO_WEEKS", "learningObjectives": [...], "projectType": "...",
                      "domain": "...", "constraints": [...] },
  "assumptions": ["Assumed solo project because none specified", "..."],
  "ideas": [ { "title": "...", "summary": "...", "problemStatement": "...", "targetAudience": "...",
               "realWorldUseCase": "...", "features": [{"title":"...","description":"...","mvp":true}],
               "stack": [{"name":"Spring Boot","role":"BACKEND"}], "alternatives": [...],
               "architectureOverview": "...", "databaseRecommendations": "...", "integrations": [...],
               "estimatedDuration": "ONE_TO_TWO_WEEKS", "estimatedHours": 60,
               "difficulty": "ADVANCED", "difficultyRationale": ["Uses message queue for ...", "..."],
               "learningOutcomes": [...], "challenges": [...], "futureImprovements": [...],
               "matchExplanation": "...", "relevanceRank": 1 } ]
}
```

### 4.4 Validation pipeline (every structured response)
1. **Parse** into Java records with Jackson, `FAIL_ON_UNKNOWN_PROPERTIES=false`.
2. **Bean Validation:** sizes (3–5 ideas, 3–12 features, string length caps), enums, required fields.
3. **Domain rules:**
   - Ideas must be distinct. Normalised titles are compared, and Jaccard similarity over the stack and category must stay below a threshold.
   - The difficulty rationale must not be empty.
   - The duration must match the requested one, or the change must appear in the assumptions.
   - Roadmaps: tasks across all 5 phases, every dependency pointing at an existing task, no cycles, and total MVP effort within ~1.3× of the timeframe budget.
4. **Sanitise:** strip control characters and HTML tags, trim, truncate. Technologies are normalised to the catalog (fuzzy slug match). Unknown technologies are inserted as `curated=false`.
5. **On failure:** one **repair attempt** that sends the validation errors back to the model. If that also fails, the job is marked `FAILED` with `AI_INVALID_OUTPUT` and the user sees "Try again". Malformed output is **never** persisted as an idea.

Separately, the frontend renders AI text as **plain text or sanitised Markdown** (`react-markdown` without raw HTML, links get `rel="noopener noreferrer nofollow"`) and never uses `dangerouslySetInnerHTML`. AI output is never executed or used to build queries.

### 4.5 Reliability, limits and cost
| Concern | Mechanism |
|---|---|
| Timeouts | 10 s connect timeout. Read timeout per tier: 90 s for discovery and roadmap, 45 s for mentor. |
| Retries | Resilience4j: 2 retries on 429, 5xx and IO errors. Exponential backoff with jitter, honouring `Retry-After`. No retries on 4xx validation errors. |
| Rate limits | Per user: discovery 15/hour, roadmap 10/hour, explore 10/hour, mentor 60/hour. Login: 10/min per IP and per email. Responses are `429` + `Retry-After`. All limits are configurable. |
| Budget | Optional daily token budget per user (`devforge.ai.budget.daily-tokens`). Once exceeded, calls return `429 AI_BUDGET_EXCEEDED`. |
| Concurrency | At most 2 running discovery jobs per user. A bounded executor (`core=4, max=8, queue=100`) rejects with `503` when saturated. |
| Usage | Every call writes `ai_usage` (tokens from the provider response, cost from a configurable per-model price table). |
| Logging | Logs record the operation, prompt version, model, latency, token counts and outcome. **Prompts, user text, AI content and keys are never logged.** Logs are structured JSON in prod (Logback + logstash encoder), with an MDC request id. |
| Stale jobs | On startup, jobs left `RUNNING` for more than 5 minutes are marked `FAILED` (`JOB_INTERRUPTED`). |

### 4.6 Async job flow (discovery, roadmap, explore)
```
POST /api/v1/discovery/search  → 202 {requestId, status:PENDING}
  executor: RUNNING → AiGateway → validate → persist ideas (one transaction) → SUCCEEDED
GET  /api/v1/discovery/requests/{id}  → {status, interpretation, assumptions, ideas[]}  (poll every 1.5 s, stops at a terminal status)
```
SSE could replace polling later without changing the job model.

### 4.7 Mentor (M7)
- The context is built for each turn: system prompt (guide and explain, don't dump large code, respect the chosen stack and roadmap, avoid scope creep) + idea summary + stack + current roadmap progress (task titles, statuses, current phase) + rolling `summary` + the last N messages, kept within a token budget.
- When history passes the budget, the oldest turns are folded into `summary` by a cheap FAST-tier summarisation call.
- The text response is rendered as sanitised Markdown. Streaming over SSE is a stretch goal for M7.

---

## 5. REST API contract (v1)

Base path is `/api/v1`. JSON throughout. Errors use ProblemDetail: `{type, title, status, detail, code, errors[]}`. Lists use `?page=&size=&sort=` → `{items, page, size, totalItems, totalPages}`. All endpoints except auth require a session. State-changing requests require the CSRF header.

### Auth and account
| Method | Path | Notes |
|---|---|---|
| GET | `/auth/csrf` | Sets the CSRF cookie (called on app boot) |
| POST | `/auth/register` | `{email, password, displayName}` → 201, logs in |
| POST | `/auth/login` | `{email, password}` → 200 `MeDto`. Rate limited. Rotates the session id. |
| POST | `/auth/logout` | 204 |
| GET | `/me` | `MeDto {id, email, displayName, onboardingCompleted}` |
| PUT | `/me/password` | `{currentPassword, newPassword}` |
| DELETE | `/me` | `{password}` → deletes the account and all data |

### Profile and catalog
| Method | Path | Notes |
|---|---|---|
| GET | `/profile` | `ProfileDto` |
| PUT | `/profile` | Full replace (used by onboarding and edit). Marks onboarding complete. |
| GET | `/technologies?query=&category=` | Catalog lookup for pickers |
| GET | `/profile/options` | Enum options for languages, frameworks, interests, objectives, etc. (one source of truth) |

### Discovery
| Method | Path | Notes |
|---|---|---|
| POST | `/discovery/search` | `{query, filters?}` → 202 |
| POST | `/discovery/generate` | `{wizardConfig, freeText?}` → 202 |
| POST | `/discovery/surprise` | `{}` → 202 |
| POST | `/discovery/requests/{id}/refine` | `{instruction, filters?}` → 202, new request with `parentId` |
| GET | `/discovery/requests/{id}` | Status + interpretation + assumptions + ideas |
| GET | `/discovery/requests?mode=&page=` | History (searches and generations) |
| DELETE | `/discovery/requests/{id}` | Removes the history entry. Ideas that were not saved go with it. |
| GET | `/discovery/suggestions` | Example queries (static list, profile-aware ordering) |

### Ideas
| Method | Path | Notes |
|---|---|---|
| GET | `/ideas/{id}` | Full `IdeaDetailDto` |
| GET | `/ideas?recent=true&page=` | Recently generated |
| DELETE | `/ideas/{id}` | 204 |
| POST | `/ideas/{id}/variants` | `{instruction?}` → 202, alternative versions (a discovery request with `parentIdeaId`) |

### Library (saved projects)
| Method | Path | Notes |
|---|---|---|
| PUT | `/saved-projects/{ideaId}` | Save (idempotent) → `SavedProjectDto` |
| DELETE | `/saved-projects/{ideaId}` | Unsave |
| PATCH | `/saved-projects/{ideaId}` | `{status?, favorite?, notes?, version}` |
| GET | `/saved-projects?status=&favorite=&difficulty=&tech=&q=&sort=&page=` | Search and filter |

### Roadmaps
| Method | Path | Notes |
|---|---|---|
| POST | `/ideas/{id}/roadmaps` | `{timeframe?, refinement?}` → 202 (new version, becomes current on success) |
| GET | `/ideas/{id}/roadmap` | The current roadmap with phases, tasks and progress `{doneTasks, totalTasks, mvpDone, mvpTotal, effortDone, effortTotal}` |
| GET | `/ideas/{id}/roadmaps` | Version list |
| GET | `/roadmap-jobs/{jobId}` | Job status |
| POST | `/roadmaps/{id}/tasks` | Add a custom task `{phaseId, title, …}` |
| PATCH | `/tasks/{taskId}` | `{title?, description?, effortHours?, priority?, status?, scope?, acceptanceCriteria?, dependsOn?, version}` |
| DELETE | `/tasks/{taskId}` | 204 |
| PUT | `/roadmaps/{id}/phases/{phaseId}/order` | `{taskIds: [...]}` reorder (also moves tasks between phases) |

### Explore (M6)
| Method | Path | Notes |
|---|---|---|
| POST | `/explore/compare` | `{ideaIds: [1..3]}` → 202 |
| POST | `/ideas/{id}/architecture-challenge` | → 202 (Junior / Mid / Senior levels) |
| POST | `/ideas/{id}/stack-experiments` | `{stacks?: [[...],[...]]}` → 202 (defaults chosen by the AI from the profile) |
| GET | `/explorations/{id}` · `/ideas/{id}/explorations?kind=` | Results and history |

### Mentor (M7)
| Method | Path | Notes |
|---|---|---|
| POST | `/ideas/{id}/mentor/conversations` | Create |
| GET | `/ideas/{id}/mentor/conversations` | List |
| GET | `/mentor/conversations/{cid}/messages?before=&size=` | Cursor pagination |
| POST | `/mentor/conversations/{cid}/messages` | `{content}` → assistant message (synchronous, 45 s timeout; SSE later) |
| DELETE | `/mentor/conversations/{cid}` | 204 |

### Settings
| Method | Path | Notes |
|---|---|---|
| GET / PUT | `/settings` | Theme, default discovery mode |
| GET | `/settings/usage?from=&to=` | The user's AI usage totals |

Stable error codes include: `VALIDATION_FAILED`, `NOT_FOUND`, `CONFLICT_VERSION`, `RATE_LIMITED`, `AI_BUDGET_EXCEEDED`, `AI_PROVIDER_NOT_CONFIGURED`, `AI_PROVIDER_UNAVAILABLE`, `AI_INVALID_OUTPUT`, `JOB_INTERRUPTED`, `EMAIL_TAKEN`, `BAD_CREDENTIALS`.

---

## 6. Frontend approach
- **Data:** TanStack Query for all server state. The query key factory lives in `api/queryKeys.ts`. Polling uses `refetchInterval` while the status is not terminal. Small edits (task status, favorite) update optimistically and roll back on error.
- **Forms:** react-hook-form + zod. The zod schemas mirror the backend's validation limits, but the backend is still the authority.
- **Discover page:** two tabs (`Search` | `Generate`) synced to `?mode=`. Search has a large textarea, clickable suggestion chips, a collapsible filters panel, Search and Surprise Me buttons, and Clear. Results show an "Interpreted as…" chip row plus an assumptions banner, the ranked cards, and a Refine input under the results. A history drawer reopens previous requests.
- **Generator wizard:** 5 short steps. Every step except the summary can be skipped. "Let AI recommend" is the default.
- **Roadmap:** phase accordion (mobile) / columns (desktop). Tasks can be checked off and edited in a side sheet. Drag-and-drop reorder uses dnd-kit with a keyboard-accessible alternative (move up/down). MVP and optional tasks are visually separated. Progress bar per phase and overall.
- **Accessibility:** shadcn/Radix primitives, focus management in dialogs and the wizard, `aria-live` for job progress, colour-contrast checks in both themes, full keyboard navigation.
- **States:** every data view has skeleton, error (with retry) and empty states. Empty states lead new users towards onboarding, then Discover.

---

## 7. Security checklist (mapped to §18)
- Spring Security: session auth, `SessionCreationPolicy.IF_REQUIRED`, session fixation protection (new session id on login), 7-day idle timeout (configurable). Logout invalidates the session.
- CSRF is enabled (cookie-to-header pattern, the right fit for a same-origin SPA with cookie auth). CORS is closed by default. In dev the Vite proxy keeps everything same-origin. Origins are configurable if the deployment splits origins.
- Argon2id hashing. Password policy: at least 10 characters, checked against a small list of common passwords. Login errors do not reveal whether the email exists.
- Ownership: repository queries are scoped by `user_id`, missing rows return 404, and a test suite checks cross-user access.
- Input validation on every DTO (`@Valid`, size caps on free text: query ≤ 1,000 characters, notes ≤ 10k, mentor message ≤ 8k). Request bodies are capped at 1 MB.
- Security headers: CSP (`default-src 'self'`), `X-Content-Type-Options`, `Referrer-Policy`, `frame-ancestors 'none'`, HSTS in prod.
- Secrets only come from the environment (`.env` is git-ignored; `.env.example` is committed). Startup fails in prod if required secrets are missing.
- Dependency scanning: OWASP Dependency-Check or GitHub Dependabot, and `pnpm audit` in CI (M8).
- Actuator: only `health` and `info` are exposed publicly. `prometheus` sits behind config and a network restriction.

---

## 8. Risks, assumptions and trade-offs

| Risk | Impact | Mitigation |
|---|---|---|
| Generic or repetitive AI ideas | Core value fails | Strong rubric and banned-idea list in prompts, a server-shuffled "angle" per idea, a distinctness check plus repair, versioned prompts, and a small offline **prompt evaluation set** (20 queries, run manually with a checklist each time the prompt version changes) |
| Malformed or partial JSON | Errors or bad data | Strict JSON Schema mode, validation, one repair attempt, transactional persistence |
| Latency of 15–60 s | Poor UX, timeouts | Async jobs with polling, progress UI, the FAST tier for interpretation-only work if we ever split calls |
| Cost overrun / abuse | Money | Per-user rate limits, a daily token budget, usage tracking, max output tokens per operation |
| Prompt injection through user text | Manipulated output | Delimited user content, an instruction hierarchy, output validation, no tools or actions for the model, output treated as data |
| Scope creep (M6/M7 are large) | MVP slips | MVP = M1–M5, with hard exit criteria. Advanced features only after the MVP acceptance checklist passes. |
| Model and API changes | Breakage | Provider abstraction, model names in config, WireMock contract tests |
| jsonb details drift | Old ideas render badly | `details_schema_version`, plus tolerant readers in the DTO mapper |
| Single-instance assumptions (in-memory rate limits, in-process jobs) | Scaling limit | Documented. Sessions are already in the DB. Bucket4j can move to Redis and the job runner to a DB-polled queue when needed. |

**Trade-offs taken deliberately**
- *Session + CSRF instead of JWT:* safer for a same-origin SPA and revocable. The cost is CSRF plumbing.
- *Merged discovery history table:* fewer tables and simpler refinement chains. The cost is a deviation from the suggested entity list, documented here.
- *jsonb for narrative idea sections:* schema flexibility while prompts are iterated. The cost is weaker relational guarantees for that content, which is never filtered on.
- *One-call interpretation + generation:* lower latency and cost. The cost is a larger prompt; the call can be split later if quality needs it.
- *Polling instead of WebSockets/SSE:* the simplest robust choice. SSE can be added later without changing the backend job model.

---

## 9. Implementation order (summary)
See **[ROADMAP.md](ROADMAP.md)** for details. M1 Foundation → M2 Profiles → M3 Discovery MVP → M4 Project Management → M5 AI Roadmaps (**MVP complete**) → M6 Comparison and Learning → M7 AI Mentor → M8 Quality and Deployment. CI runs from M1, and tests are written alongside each milestone rather than saved for M8.

## 10. Open questions for review (none block M1)
1. Is **session-cookie auth** acceptable, or is a token API needed for future mobile or CLI clients? (That can be added later as a separate filter chain.)
2. Preferred **default models and monthly budget**? The plan assumes a cost-efficient model for discovery and roadmaps and a cheaper one for summarisation, both set in config.
3. Should **unsaved ideas be purged** automatically (e.g. after 30 days), or kept indefinitely?
4. Is a specific **deployment target** preferred for M8 documentation?
