#!/usr/bin/env bash
# Copies the "public" schema (tables, data, sequences, Flyway history) from the primary database to the standby.
# The standby is replaced in ONE transaction: if anything fails, the standby is left exactly as it was.
#
# Required environment variables (libpq URLs, for example postgresql://user:pass@host:5432/db?sslmode=require):
#   PRIMARY_DB_URL   the database that is the source of truth (Supabase session pooler URL)
#   STANDBY_DB_URL   the database that receives the copy (Render Postgres external URL)
# Optional:
#   PG_VERSION       PostgreSQL client version to use, at least the version of both databases (default 17)
set -euo pipefail

: "${PRIMARY_DB_URL:?PRIMARY_DB_URL is not set}"
: "${STANDBY_DB_URL:?STANDBY_DB_URL is not set}"
PG_VERSION="${PG_VERSION:-17}"
IMAGE="postgres:${PG_VERSION}-alpine"
DUMP_FILE="$(mktemp)"
trap 'rm -f "$DUMP_FILE"' EXIT

echo "Dumping the public schema from the primary (client PostgreSQL ${PG_VERSION})..."
docker run --rm -e PRIMARY_DB_URL "$IMAGE" sh -c \
  'pg_dump "$PRIMARY_DB_URL" --schema=public --clean --if-exists --no-owner --no-privileges --no-comments' \
  > "$DUMP_FILE"

if [ ! -s "$DUMP_FILE" ]; then
  echo "The dump is empty, refusing to touch the standby" >&2
  exit 1
fi
echo "Dump size: $(wc -c < "$DUMP_FILE") bytes"

echo "Restoring into the standby (single transaction)..."
docker run --rm -i -e STANDBY_DB_URL "$IMAGE" sh -c \
  'psql "$STANDBY_DB_URL" -v ON_ERROR_STOP=1 --single-transaction --quiet' \
  < "$DUMP_FILE"

echo "Row counts after the copy (standby):"
docker run --rm -i -e STANDBY_DB_URL "$IMAGE" sh -c 'psql "$STANDBY_DB_URL" -At' <<'SQL'
select 'users', count(*) from users
union all
select 'service_requests', count(*) from service_requests;
SQL

echo "Standby sync finished"
