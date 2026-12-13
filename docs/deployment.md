# Deploying DevForge

This guide deploys a released version on one Linux host with Docker. It assumes a domain name
pointing at the host. Everything runs from `docker-compose.prod.yml` and released images.

## 1. What runs where

```
Internet ──HTTPS──► reverse proxy (Caddy or nginx, TLS, HSTS)
                        │ http://127.0.0.1:3000
                        ▼
                   frontend (nginx: SPA + /api proxy) ──► backend (Spring Boot :8080) ──► postgres
```

Only the reverse proxy is reachable from outside. The frontend container listens on loopback, and
the backend and database are reachable only inside the Compose network. `/actuator` is not proxied.

## 2. Requirements

- Docker Engine 24+ with the Compose plugin.
- 2 vCPU and 2 GB RAM are enough for a small team (the backend uses up to 75% of its container's memory).
- Outbound HTTPS to the AI provider (`api.openai.com` by default).

## 3. Configure

Create `/opt/devforge/.env` (readable by root only: `chmod 600 .env`):

```dotenv
DEVFORGE_VERSION=1.0.0          # a released tag without the "v"
DB_USERNAME=devforge
DB_PASSWORD=<long random value>   # e.g. openssl rand -base64 32
OPENAI_API_KEY=sk-...           # leave empty to run without AI features
APP_BASE_URL=https://devforge.example.com   # public URL; used in email links
MAIL_FROM=DevForge <no-reply@devforge.example.com>
SMTP_HOST=smtp.example.com      # any SMTP relay (Postmark, SES, Mailgun, your provider)
SMTP_PORT=587                   # STARTTLS; set SMTP_STARTTLS=false only for a local relay
SMTP_USERNAME=<smtp user>
SMTP_PASSWORD=<smtp password>
# Optional:
# AI_DAILY_TOKEN_BUDGET=300000
# AI_DISCOVERY_PER_HOUR=15  AI_ROADMAP_PER_HOUR=10  AI_EXPLORE_PER_HOUR=10  AI_MENTOR_PER_HOUR=60
# UNSAVED_IDEA_RETENTION=30d    # purge ideas nobody saved after 30 days (default: keep)
# SESSION_TIMEOUT=7d
```

The README's "Configuration" table lists every variable. The `prod` profile, which the Compose file
enables, refuses to start without database credentials, marks the session cookie `Secure`, trusts
`X-Forwarded-*` headers from the proxy chain, disables Swagger and logs structured JSON (ECS).

Without `SMTP_HOST` the app still runs, but verification and password-reset emails are not sent
(the `prod` profile never writes their links to the log), so users cannot recover a forgotten
password. Send failures are logged at ERROR by `AccountEmailService`; they do not affect
`/actuator/health`.

Copy `docker-compose.prod.yml` next to the `.env` file.

## 4. Start

```bash
cd /opt/devforge
docker compose -f docker-compose.prod.yml --env-file .env pull
docker compose -f docker-compose.prod.yml --env-file .env up -d
docker compose -f docker-compose.prod.yml ps        # all services "healthy"
```

Flyway applies database migrations when the backend starts. The backend reports healthy only after
that, so the frontend starts once the schema is current.

## 5. TLS with a reverse proxy

**Caddy** (gets and renews certificates automatically). `/etc/caddy/Caddyfile`:

```caddy
devforge.example.com {
    encode zstd gzip
    header Strict-Transport-Security "max-age=31536000; includeSubDomains"
    reverse_proxy 127.0.0.1:3000 {
        header_up X-Forwarded-Proto https
    }
}
```

**nginx** (certificates from certbot):

```nginx
server {
    listen 443 ssl http2;
    server_name devforge.example.com;
    ssl_certificate     /etc/letsencrypt/live/devforge.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/devforge.example.com/privkey.pem;
    add_header Strict-Transport-Security "max-age=31536000; includeSubDomains" always;

    location / {
        proxy_pass http://127.0.0.1:3000;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto https;
        proxy_read_timeout 120s;   # mentor answers and AI calls can take a while
    }
}
server {
    listen 80;
    server_name devforge.example.com;
    return 301 https://$host$request_uri;
}
```

The SPA's own security headers (CSP, frame and referrer policies) come from the frontend container.
HSTS belongs on the proxy because only the proxy speaks HTTPS.

## 6. Backups

The database is the only state. Back it up daily with `pg_dump`, for example from cron:

```bash
# /etc/cron.d/devforge-backup: 02:15 every day, keep 14 days
15 2 * * * root cd /opt/devforge && docker compose -f docker-compose.prod.yml exec -T postgres \
  pg_dump -U devforge -Fc devforge > /var/backups/devforge/devforge-$(date +\%F).dump \
  && find /var/backups/devforge -name '*.dump' -mtime +14 -delete
```

Copy the dumps off the host (object storage or another machine). **Test a restore** regularly:

```bash
docker compose -f docker-compose.prod.yml stop backend
docker compose -f docker-compose.prod.yml exec -T postgres \
  pg_restore -U devforge -d devforge --clean --if-exists < /var/backups/devforge/devforge-2026-12-01.dump
docker compose -f docker-compose.prod.yml start backend
```

## 7. Upgrades and rollback

1. Read the release notes for the new tag.
2. Take a backup (section 6).
3. Set `DEVFORGE_VERSION` to the new version, then `pull` and `up -d`. Flyway applies new
   migrations on startup.

**Rollback.** Flyway Community has no automatic "undo". Migrations are written to be additive
(new tables and columns, no destructive changes in the same release that stops using them), so the
previous image usually runs against the newer schema. If it does not:

1. Stop the backend.
2. Restore the backup taken before the upgrade.
3. Set `DEVFORGE_VERSION` back and run `up -d`.

Data written between the upgrade and the restore is lost, so roll back quickly or not at all.

## 8. Operations

- **Health:** the containers have health checks. The backend serves
  `/actuator/health/liveness` and `/actuator/health/readiness` inside the network.
- **Logs:** `docker compose -f docker-compose.prod.yml logs -f backend` (JSON, one event per line,
  with a request id). Prompts, user text, AI output and keys are never logged.
- **Metrics:** set `ACTUATOR_EXPOSURE=health,info,prometheus` and scrape
  `http://backend:8080/actuator/prometheus` from a Prometheus container on the same Compose network.
  Do not publish it. Useful series: `devforge_ai_calls_seconds_*` (latency by operation, model and
  outcome), `devforge_ai_tokens_total` (by direction), `devforge_ai_cost_usd_total`, plus the standard
  JVM, HTTP and connection-pool metrics.
- **Housekeeping:** a daily job (03:30 by default, `HOUSEKEEPING_CRON`) removes unused custom
  technologies and, when `UNSAVED_IDEA_RETENTION` is set, old ideas nobody saved (never ideas with a
  roadmap or mentor conversation). Expired sessions are cleaned every 15 minutes.
- **AI costs:** each call is recorded in the `ai_usage` table with tokens and estimated cost.
  `AI_DAILY_TOKEN_BUDGET` caps each user per UTC day.

## 9. Releasing a new version (maintainers)

```bash
git tag v1.0.0
git push origin v1.0.0
```

The Release workflow builds both images, pushes them to
`ghcr.io/<owner>/devforge-backend` and `ghcr.io/<owner>/devforge-frontend` (tags `1.0.0`, `1.0`
and `latest`), and creates a GitHub release with generated notes. GitHub publishes new packages as
private by default: make them public, or log the server in with `docker login ghcr.io` using a token
that can read packages.
