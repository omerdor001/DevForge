#!/usr/bin/env bash
# Repeatable EXPLAIN review (docs/performance/explain-review.md):
#   1. starts a throwaway PostgreSQL 16 container,
#   2. applies the Flyway migrations in version order,
#   3. loads production-sized synthetic data (seed.sql, a few minutes),
#   4. runs explain.sql and writes the plans to scripts/perf/out/explain.txt.
# Usage: scripts/perf/run.sh [--keep]   (--keep leaves the container running for ad-hoc queries)
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
name=devforge-perf
out="$here/out"
keep="${1:-}"
mkdir -p "$out"

# Docker needs native paths for bind mounts; on Git Bash (Windows) convert them and stop MSYS
# from rewriting the container-side paths.
host_path() { if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else printf '%s' "$1"; fi; }
export MSYS_NO_PATHCONV=1

docker rm -f "$name" >/dev/null 2>&1 || true
docker run -d --name "$name" --shm-size=1g -e POSTGRES_PASSWORD=perf -e POSTGRES_DB=devforge \
  -v "$(host_path "$repo/backend/src/main/resources/db/migration"):/migrations:ro" \
  -v "$(host_path "$here"):/perf:ro" \
  postgres:16-alpine -c shared_buffers=512MB -c work_mem=16MB -c maintenance_work_mem=256MB >/dev/null
cleanup() { [ "$keep" = "--keep" ] || docker rm -f "$name" >/dev/null; }
trap cleanup EXIT

# The entrypoint starts a temporary server for initialisation first; wait for the real one.
until docker exec "$name" sh -c 'pg_isready -q -h 127.0.0.1 -U postgres -d devforge'; do sleep 1; done

psql() { docker exec -i "$name" psql -h 127.0.0.1 -U postgres -d devforge -v ON_ERROR_STOP=1 -q "$@"; }

echo "Applying migrations"
for f in $(docker exec "$name" sh -c 'ls /migrations/V*.sql' | sort -t V -k2 -n); do
  psql -f "$f"
done

echo "Seeding (takes a few minutes)"
time psql -f /perf/seed.sql

echo "Running EXPLAIN"
psql -f /perf/explain.sql > "$out/explain.txt"
echo "Plans written to $out/explain.txt"
