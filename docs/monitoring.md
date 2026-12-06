# Monitoring with Prometheus and Grafana

The backend publishes metrics, Prometheus collects them every 15 seconds, and Grafana draws them on a ready-made dashboard.

```mermaid
flowchart LR
  app["Spring Boot app<br/>/actuator/prometheus"] -->|scraped every 15 s| prom[Prometheus :9090]
  prom -->|PromQL queries| graf["Grafana :3000<br/>CampusFix overview"]
  app --> db[(PostgreSQL)]
```

## Start it

```bash
docker compose --profile monitoring up -d --build
```

| What | URL | Login |
|---|---|---|
| API | http://localhost:8081 | |
| Raw metrics | http://localhost:8081/actuator/prometheus | none |
| Prometheus | http://localhost:9090 (Status -> Targets: `campusfix` must be **UP**) | none |
| Grafana | http://localhost:3000 (opens on the **CampusFix overview** dashboard) | `admin` / `GRAFANA_ADMIN_PASSWORD` from `.env`, default `admin` |

A plain `docker compose up` does not start Prometheus or Grafana. The `monitoring` profile does.

## Fill the dashboard with traffic

A quiet system gives empty graphs, so generate some activity (Node 18 or newer, no packages needed):

```bash
ADMIN_EMAIL=admin@campus.edu ADMIN_PASSWORD=your-admin-password node ops/monitoring/generate-traffic.mjs 30
```

The script registers a demo user, creates requests in random categories, and (when an admin account is given) assigns, starts, resolves and confirms them. It also makes a few deliberate mistakes (404, 401, 403, 400) so the error panels move. Without admin credentials it only creates requests.

## What the dashboard shows

| Panel | Metric | What it tells you |
|---|---|---|
| Application | `up` | Prometheus can reach the app |
| Requests created | `campusfix_requests_submitted_total` | Business metric: maintenance requests submitted |
| Open requests | `campusfix_requests_by_status` | Requests not closed yet |
| Avg resolution time | `campusfix_requests_resolution_time_seconds` | Time from submission until resolved |
| Server errors | `http_server_requests_seconds_count{outcome="SERVER_ERROR"}` | HTTP 5xx in the last 5 minutes |
| Request rate | `http_server_requests_seconds_count` | Traffic per second by outcome |
| Latency p50 / p95 / p99 | `http_server_requests_seconds_bucket` | How long requests take |
| Errors | same, `CLIENT_ERROR` and `SERVER_ERROR` | 4xx (caller mistakes) against 5xx (server failures) |
| Slowest endpoints | same, grouped by `uri` | Where to look when latency grows |
| Requests created per category | `campusfix_requests_submitted_total{category}` | Which kind of problem is reported most |
| Requests by status | `campusfix_requests_by_status` | The lifecycle backlog right now |
| Status changes | `campusfix_requests_transitions_total` | Work moving through the lifecycle |
| JVM heap memory | `jvm_memory_*_bytes{area="heap"}` | Memory use |
| Database connection pool | `hikaricp_connections_*` | Active, idle and waiting connections to PostgreSQL |
| CPU usage, GC pauses | `process_cpu_usage`, `jvm_gc_pause_seconds` | Resource pressure |

## How the metrics are produced

- **Standard metrics** (HTTP, JVM, connection pool) come from Spring Boot Actuator and Micrometer. `micrometer-registry-prometheus` formats them for Prometheus.
- **Request metrics** are published by `RequestMetricsListener`, which listens to the same `RequestStatusChangedEvent` as the history and notification observers (Observer pattern).
- **Status counts** come from `RequestGauges`, which reads them from the database each time Prometheus scrapes, so they are always current.
- Every metric carries the label `application="campusfix-backend"`.
- Latency buckets are switched on for `http.server.requests` in `application.yml`; without them the p95 and p99 panels would be empty.

## Security

`/actuator/prometheus` is only exposed when the environment variable `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE` contains `prometheus`. `docker-compose.yml` sets it for local use. The Render deployment does not set it, so the production endpoint answers 404 and nothing is revealed. Only `health` and `info` are exposed there.

## Checking it works

1. `docker compose --profile monitoring ps` shows `prometheus` and `grafana` running.
2. Prometheus -> Status -> Targets: the `campusfix` target is **UP**.
3. In the Prometheus query box, `campusfix_requests_submitted_total` returns data after you create a request.
4. The Grafana dashboard panels fill in within about 30 seconds of running the traffic script.

## Troubleshooting

| Problem | Likely cause |
|---|---|
| Target is DOWN, `connection refused` | The app container is still starting (Flyway runs first), or it crashed. Check `docker compose logs app`. |
| Target is DOWN, `404` | The app runs without the compose environment variable. Start it with `docker compose`, or set `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE=health,info,prometheus`. |
| Latency panels are empty | Nothing but actuator traffic yet; run the traffic script. |
| Grafana asks for a new password | Set `GRAFANA_ADMIN_PASSWORD` in `.env` before the first start, or change it in the UI. |
| Dashboard changes vanish | Edit `ops/monitoring/grafana/dashboards/campusfix.json` (export from the UI with Share -> Export) and commit it. |
