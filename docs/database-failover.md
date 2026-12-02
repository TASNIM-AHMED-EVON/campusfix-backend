# Database failover runbook

CampusFix keeps two PostgreSQL databases so that one platform going down does not stop the application.

```mermaid
flowchart LR
  app[Spring Boot app] -->|normal operation| primary[(Supabase - primary)]
  app -.->|only if the primary is unreachable| standby[(Render Postgres - standby)]
  gha[GitHub Actions, every 6 hours] -->|pg_dump| primary
  gha -->|restore in one transaction| standby
```

## Why not logical replication

Render only offers logical replication to Pro workspaces with a database of at least 10 GB, and it has to be switched on by Render support.
A free Render Postgres cannot take part, so the standby is refreshed by a scheduled copy instead.

| | Scheduled copy (used here) | Logical replication |
|---|---|---|
| Works with a free Render Postgres | Yes | No |
| Data that can be lost in a failover | Up to 6 hours | Seconds |
| Copies sequences (so new ids do not clash) | Yes, included in the dump | No, needs a manual step |

## How it works

1. **Every 6 hours** the `Database standby sync` workflow dumps the `public` schema of the primary and restores it into the standby inside one transaction.
   If anything fails, the standby stays exactly as it was and the workflow turns red.
   The copy also counts as activity on Supabase, which helps stop a Free project from being paused.
2. **The application** uses the primary. If it cannot get a connection, it switches to the standby, logs an ERROR, and **stays on the standby until it is restarted**.
   It never switches back by itself, because that could hide the writes made on the standby.
3. **`GET /api/admin/database`** (admin only) shows which database is active.

## One-time setup

1. Supabase -> Project Settings -> Infrastructure: note the PostgreSQL major version.
2. Render -> New -> Postgres (Free). Choose a **PostgreSQL version equal to or higher than Supabase's**. Copy the **External Database URL**.
3. GitHub -> Settings -> Secrets and variables -> Actions:
   - Secret `PRIMARY_DB_URL`: the Supabase **Session pooler** URL in the form `postgresql://postgres.<ref>:<password>@<pooler-host>:5432/postgres?sslmode=require`
   - Secret `STANDBY_DB_URL`: the Render external URL
   - Variable `PG_VERSION`: the Supabase major version (for example `17`). The default is 17.
4. Render service -> Environment: set `STANDBY_DB_URL` (JDBC form: `jdbc:postgresql://<host>:5432/<db>?sslmode=require`), `STANDBY_DB_USERNAME`, `STANDBY_DB_PASSWORD`.
5. GitHub -> Actions -> **Database standby sync** -> Run workflow. Check that the log ends with `Standby sync finished`.

## When the primary goes down

The application already switched to the standby by itself. Then:

1. Set the repository variable `DB_SYNC_ENABLED` to `false` so the next scheduled run does not overwrite the standby.
2. Check `GET /api/admin/database`: it should say `standby`.
3. Make the standby the official primary: on Render set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` to the standby values and empty the three `STANDBY_*` variables, then redeploy.
   Otherwise a restart would try the old primary first and hide the new data.
4. When the old platform is back, rebuild it from the new primary (copy data in the opposite direction), then switch back deliberately.

## Limits to know about

- Free Render Postgres **expires 30 days after creation** (then 14 days of grace before deletion) and has no backups. Create a new one before it expires and re-run the sync.
- Free Supabase projects are **paused after about a week of low activity**. A paused project can be resumed from the dashboard.
- Data written to the primary less than 6 hours before a failure may be missing on the standby.
- Failover is automatic, but returning to the primary is always a manual decision.
