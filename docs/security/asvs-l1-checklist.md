# Security checklist: OWASP ASVS 4.0.3, Level 1

Status of DevForge against the ASVS Level 1 requirements that apply to it. **Evidence** points at
the code or the automated test that shows each control. Items marked **Owner** need a decision or
an action from the project owner; the release is signed off when those are resolved (section 13).

Legend: ✅ met · ⚠️ partly met / owner action · ➖ not applicable

## 1. Authentication (V2)

| Requirement | Status | Evidence |
|---|---|---|
| Passwords of at least 10 characters, at most 128, any characters allowed (2.1.1–2.1.4) | ✅ | `PasswordPolicy`, `PasswordPolicyTest` |
| Common passwords rejected (2.1.7) | ⚠️ | A small deny-list only. A breached-password check (k-anonymity) would need an outbound service; **Owner:** decide whether that is wanted. |
| Passwords stored with a slow, salted hash (2.4.1) | ✅ | Argon2id (`SecurityConfig`, Spring Security v5.8 defaults) |
| Anti-automation on login and registration (2.2.1) | ✅ | Per-IP and per-email limits (`RateLimiter`), `AuthFlowIT` 429 test |
| Generic error for bad credentials (2.2.x, user enumeration) | ✅ | `BAD_CREDENTIALS` for unknown email and wrong password alike, `AuthFlowIT` |
| Password change needs the current password (2.1.6) | ✅ | `PUT /me/password`, `AccountSecurityIT` |
| Account deletion needs the password and removes all data (privacy) | ✅ | `DELETE /me`, `AccountSecurityIT` |
| Email verification and password reset (2.5) | ✅ | 256-bit random, single-use tokens; only their SHA-256 hash is stored (`account_tokens`). Verify links last 48 h, reset links 30 min; a new link replaces older ones. Reset requests answer 202 for any address (no enumeration) and are limited per IP and per address (3/h). A reset signs out every session. Links are never logged in prod. `AccountEmailIT`. **Owner:** configure an SMTP provider (`docs/deployment.md`, section 3). |
| No default accounts or credentials (2.5.x / 14.1) | ✅ | None exist; prod refuses to start without DB credentials |

## 2. Session management (V3)

| Requirement | Status | Evidence |
|---|---|---|
| Session id only in a cookie, never in URLs (3.1.1) | ✅ | Spring Session JDBC cookie `DEVFORGE_SESSION` |
| New session id on login (3.2.1) | ✅ | `ChangeSessionIdAuthenticationStrategy` |
| Logout and password change invalidate sessions (3.3.1, 3.3.3) | ✅ | `AuthFlowIT`, `AccountSecurityIT` (other sessions signed out) |
| Idle timeout (3.3.2) | ✅ | `SESSION_TIMEOUT`, default 7 days |
| Cookie flags `Secure`, `HttpOnly`, `SameSite=Lax` (3.4.1–3.4.3) | ✅ | `application.yml`; `Secure` forced in prod |
| CSRF protection for state-changing requests (4.2.2 / 13.2.3) | ✅ | Cookie-to-header token, `AuthFlowIT` "request without CSRF → 403" |

## 3. Access control (V4)

| Requirement | Status | Evidence |
|---|---|---|
| Deny by default; every endpoint except sign-in requires a session (4.1.1, 4.1.3) | ✅ | `SecurityConfig` (`anyRequest().authenticated()`), unauthenticated tests in `LibraryIT` |
| Users can only reach their own data (4.2.1, IDOR) | ✅ | All queries filter by the session user. Another user's id gives 404, without revealing whether it exists. See the ownership audit below. |
| No admin interface exposed (4.3.1) | ➖ | There is none. `/actuator` only exposes health and info, and is not proxied publicly. |

### Ownership audit

Every endpoint that takes an id has an integration test showing that another user gets 404 and that
nothing changes for the owner:

| Area | Endpoints | Test |
|---|---|---|
| Discovery | get, refine, delete request; history list | `DiscoveryIT.requestsAndIdeasArePrivate`, `LibraryIT.everyEndpointIsScopedToTheOwner` |
| Ideas | get, list, delete, variants | `DiscoveryIT`, `LibraryIT.everyEndpointIsScopedToTheOwner` |
| Library | get, save, patch, unsave, list | `LibraryIT.everyEndpointIsScopedToTheOwner` |
| Roadmaps | generate, current, versions, get, add task, reorder, patch task, delete task | `RoadmapIT.everyRoadmapEndpointIsScopedToTheOwner` |
| Explore | compare (mixed owners), architecture, stacks, get, delete, history, adopt | `ExploreIT.comparisonRequestsAreValidatedAndOwnershipChecked`, `ExploreIT.explorationsAreScopedToTheOwnerAndCanBeDeleted` |
| Mentor | create, list, get, messages, send, delete | `MentorIT.conversationsAreScopedToTheOwnerAndDeletedWithTheIdea` |
| Profile, settings, account | no ids: always the session user | ➖ |

## 4. Validation, sanitisation and encoding (V5)

| Requirement | Status | Evidence |
|---|---|---|
| Input validated on the server (types, enums, lengths, list sizes) (5.1.3) | ✅ | Bean Validation on every request DTO; `ProblemDetail` 400 with field errors |
| Text normalised before storage (control characters removed, lengths capped) | ✅ | `TextSanitizer`, `ExplorationContent.sanitize` |
| Output encoded for its context; no HTML from users or AI (5.3.x) | ✅ | React escapes all text; mentor Markdown is rendered with raw HTML skipped, images dropped and unsafe URLs removed. `mentor.test.tsx` proves XSS payloads stay inert. |
| No SQL injection (5.3.4) | ✅ | JPA and parameterised queries only; AI output is never used to build queries |
| Prompt injection limited to the user's own data | ✅ | User text is wrapped in `<user_request>` tags and treated as data by the system prompts; AI output is validated against a schema before use and is never executed |
| No deserialisation of untrusted types (5.5.x) | ✅ | Jackson maps to fixed record types; unknown properties are ignored in AI output |

## 5. Errors and logging (V7)

| Requirement | Status | Evidence |
|---|---|---|
| Generic error messages, no stack traces (7.4.1) | ✅ | `include-stacktrace: never`, `GlobalExceptionHandler` ProblemDetail with stable codes |
| No secrets or personal data in logs (7.1.1, 7.1.2) | ✅ | Prompts, user text, AI output and keys are never logged; request ids correlate events |
| Security events logged (7.1.3) | ✅ | Failed logins (`AuthController`) and rate-limit rejections (`RateLimiter`) are logged at WARN with the request id and without email, IP or user id. A separate audit store is not implemented. |

## 6. Data protection and communications (V8, V9)

| Requirement | Status | Evidence |
|---|---|---|
| TLS for all traffic, HSTS (9.1.1) | ⚠️ | Terminated by the reverse proxy; configuration in `docs/deployment.md`. **Owner:** apply it on the server. |
| No sensitive data in URLs (8.1.x) | ✅ | Ids only; credentials and content in bodies |
| Anti-caching for sensitive responses (8.2.1) | ✅ | Spring Security sets `Cache-Control: no-store` on API responses |
| Outbound calls to the AI provider over HTTPS with a key from the environment | ✅ | `OPENAI_BASE_URL` (https by default), `OPENAI_API_KEY` from env only |

## 7. API and web service (V13)

| Requirement | Status | Evidence |
|---|---|---|
| Content type checked (13.1.5) | ✅ | JSON only; 415 `UNSUPPORTED_MEDIA_TYPE` |
| CORS closed by default (14.5.3) | ✅ | `ALLOWED_ORIGINS` empty; SPA and API share the origin |
| Rate limits on expensive operations | ✅ | Per-user hourly limits for discovery, roadmaps, explorations and the mentor; daily token budget; concurrent job caps. `MentorRateLimitIT`, `DiscoveryIT.concurrentJobsPerUserAreCapped` |

## 8. Configuration and dependencies (V10, V14)

| Requirement | Status | Evidence |
|---|---|---|
| Secrets only from the environment; `.env` never committed (14.1.x) | ✅ | `.gitignore`, `.dockerignore`, prod startup checks |
| Security headers: CSP, `X-Content-Type-Options`, `X-Frame-Options`/`frame-ancestors`, `Referrer-Policy`, `Permissions-Policy` (14.4.x) | ✅ | `docker/security-headers.conf` (SPA); Spring Security defaults (API) |
| Debug features off in production (14.3.2) | ✅ | Swagger disabled in prod unless `OPENAPI_ENABLED=true`; no stack traces |
| Dependency vulnerabilities monitored (14.2.1) | ✅ | Dependabot (Maven, npm, Actions, Docker); `npm audit --omit=dev --audit-level=high` in CI |
| Backend dependency CVE scan (OWASP Dependency-Check) | ⚠️ | Not in CI: it needs an NVD API key and adds minutes to each run. Dependabot alerts cover the Maven graph. **Owner:** enable Dependabot alerts in the repository settings. |
| Secret scanning (14.1.x) | ⚠️ | **Owner:** enable GitHub secret scanning and push protection (Settings → Code security). |
| Containers run as non-root (14.1.x) | ✅ | Backend image uses a `devforge` system user |

## 9. Files and malicious code (V10, V12)

| Requirement | Status | Evidence |
|---|---|---|
| File uploads | ➖ | DevForge does not accept files |
| No code generated by AI is executed | ✅ | AI output is data only (validated JSON or Markdown shown as text) |

## 13. Sign-off

Open owner actions before `v1.0.0`:

1. Enable Dependabot alerts, secret scanning and push protection on GitHub.
2. Decide on a breached-password check (optional at L1 with the current deny-list).
3. Configure TLS and HSTS on the server (`docs/deployment.md`, section 5).
4. Configure an SMTP provider for verification and password-reset email (`docs/deployment.md`, section 3).

| Role | Name | Date | Decision |
|---|---|---|---|
| Project owner | | | |
