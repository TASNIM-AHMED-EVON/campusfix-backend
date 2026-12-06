# CampusFix Backend

[![CI/CD](https://github.com/TASNIM-AHMED-EVON/campusfix-backend/actions/workflows/ci-cd.yml/badge.svg)](https://github.com/TASNIM-AHMED-EVON/campusfix-backend/actions/workflows/ci-cd.yml)

**CampusFix is a Smart Campus Maintenance and Service Management System.** Students and staff report broken lights, leaking pipes,
dead Wi-Fi or damaged furniture. Administrators assign each problem to a maintenance technician, the technician repairs it, and the
person who reported it confirms the fix and rates the work. Every status change is recorded in a history table, the people involved are notified, and administrators see
analytics about the whole process.

This repository is the **REST API** (Spring Boot). The React web app lives in the separate `campusfix-frontend` repository.
Built for the CSE 3220 Software Engineering Lab.

| | |
|---|---|
| Frontend (Netlify) | _replace with your Netlify URL, for example `https://campusfix.netlify.app`_ |
| Backend API (Render) | _replace with your Render URL, for example `https://campusfix-backend.onrender.com`_ |
| Health check | `<backend URL>/actuator/health` |

> The free Render plan puts the service to sleep after about 15 minutes without traffic. The first request afterwards can take around a minute, so open the health check URL a few minutes before a demo.

## Contents

[Features](#features) - [Tech stack](#tech-stack) - [Architecture](#architecture) - [Database](#database-er-diagram) - [Design patterns](#design-patterns) -
[API reference](#api-reference) - [Getting started](#getting-started) - [Configuration](#configuration) - [Testing](#testing) -
[CI/CD](#cicd) - [Deployment](#deployment) - [Monitoring](#monitoring) - [Project structure](#project-structure) - [Documentation](#documentation) - [Team workflow](#team-workflow)

## Features

**Requester (student or staff member)**
- Register, log in, and submit a maintenance request with category, location, severity and the number of people affected
- A priority score and level are calculated automatically
- Edit or withdraw a request until an administrator assigns it
- Follow the status of each request on the dashboard and read notifications at every step
- Confirm the repair, or report that it is not fixed, then rate a closed request from 1 to 5 stars

**Maintenance technician**
- See the requests assigned to them, start work, record repair notes, or reject an assignment with a reason

**Administrator**
- See every request sorted by priority and assign it to a technician (technicians who specialise in the category are listed first)
- Manage categories, locations, users and each technician's specialties
- Analytics screen: requests by status, category and severity, average time to resolve, ratings, requests per day and results per technician

**Platform**
- Role-based access control with JWT: `USER`, `MAINTENANCE`, `ADMIN`
- Automatic switch to a standby database when the primary is unreachable (admins can check which one is active at `GET /api/admin/database`)
- Metrics for Prometheus and a ready-made Grafana dashboard
- Automated tests and a CI/CD pipeline that deploys only when every check is green

## Tech stack

| Area | Technology |
|---|---|
| Language and framework | Java 21, Spring Boot 3.5 (Web, Security, Data JPA, Validation, Actuator) |
| Security | Spring Security, stateless JWT (HS256), BCrypt password hashing |
| Database | PostgreSQL 16, Flyway migrations, Hibernate (schema validation only) |
| Build | Maven, multi-stage Docker image (non-root user) |
| Testing | JUnit 5, Mockito, Spring MVC tests, `@SpringBootTest` with Testcontainers (real PostgreSQL) |
| Monitoring | Micrometer, Prometheus, Grafana |
| CI/CD | GitHub Actions, Render (backend), Netlify (frontend) |
| Frontend | React 19, Vite, React Router, Axios (see the `campusfix-frontend` repository) |

## Architecture

```mermaid
flowchart LR
  user([Student, technician or admin<br/>in a web browser])

  subgraph netlify[Netlify]
    spa[React single-page app<br/>campusfix-frontend]
  end

  subgraph render[Render - Docker container]
    api[Spring Boot REST API<br/>campusfix-backend]
  end

  subgraph dbs[PostgreSQL]
    primary[(Supabase<br/>primary)]
    standby[(Render Postgres<br/>standby)]
  end

  user -->|HTTPS| spa
  spa -->|REST + JWT bearer token| api
  api -->|JDBC, normal operation| primary
  api -.->|only when the primary is unreachable| standby
  primary -.->|copied every 6 hours by GitHub Actions| standby

  subgraph local[Local monitoring - docker compose profile]
    prom[Prometheus] -->|query| graf[Grafana dashboard]
  end
  prom -->|scrapes /actuator/prometheus| api
```

The API is organised in layers: controllers validate input and check roles, services hold the business rules, repositories talk to PostgreSQL.
The request lifecycle, priority calculation and notifications use design patterns, described [below](#design-patterns).
More diagrams (backend layers, the create-request sequence, roles and access, CI/CD, failover) are in [docs/architecture.md](docs/architecture.md).

### Request lifecycle

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED : requester submits
    SUBMITTED --> ASSIGNED : admin assigns staff
    ASSIGNED --> IN_PROGRESS : staff starts work
    ASSIGNED --> SUBMITTED : staff rejects the assignment
    IN_PROGRESS --> RESOLVED : staff records repair notes
    RESOLVED --> CLOSED : requester confirms the fix
    RESOLVED --> SUBMITTED : requester says it is not fixed
    CLOSED --> [*]
```

## Database (ER diagram)

The schema is created by Flyway migrations `V1` to `V5`. Hibernate only checks that the entities match it. The many-to-many link between
technicians and categories is `staff_specialties`.

```mermaid
erDiagram
    ROLES ||--o{ USERS : "has"
    USERS ||--o{ SERVICE_REQUESTS : "reports"
    USERS |o--o{ SERVICE_REQUESTS : "is assigned"
    CATEGORIES ||--o{ SERVICE_REQUESTS : "classifies"
    LOCATIONS ||--o{ SERVICE_REQUESTS : "is where"
    SERVICE_REQUESTS ||--o{ ASSIGNMENTS : "has"
    SERVICE_REQUESTS ||--o{ STATUS_HISTORY : "records"
    SERVICE_REQUESTS ||--o{ NOTIFICATIONS : "triggers"
    SERVICE_REQUESTS ||--o| FEEDBACK : "receives"
    USERS ||--o{ ASSIGNMENTS : "works on"
    USERS ||--o{ NOTIFICATIONS : "receives"
    USERS ||--o{ FEEDBACK : "writes"
    USERS ||--o{ STAFF_SPECIALTIES : "has skills"
    CATEGORIES ||--o{ STAFF_SPECIALTIES : "needs skills"

    ROLES {
        bigint id PK
        varchar name UK "USER, MAINTENANCE, ADMIN"
    }
    USERS {
        bigint id PK
        varchar name
        varchar email UK
        varchar password "BCrypt hash"
        varchar phone
        bigint role_id FK
        boolean active
        timestamptz created_at
    }
    CATEGORIES {
        bigint id PK
        varchar name UK
        varchar description
        boolean active
    }
    LOCATIONS {
        bigint id PK
        varchar building
        varchar floor
        varchar room
        varchar description
    }
    SERVICE_REQUESTS {
        bigint id PK
        bigint requester_id FK
        bigint category_id FK
        bigint location_id FK
        bigint assigned_staff_id FK
        varchar title
        varchar description
        varchar severity "LOW to CRITICAL"
        int affected_people
        int priority_score
        varchar priority_level
        varchar status "SUBMITTED to CLOSED"
        varchar resolution_notes
        timestamptz created_at
        timestamptz resolved_at
        timestamptz closed_at
    }
    ASSIGNMENTS {
        bigint id PK
        bigint request_id FK
        bigint staff_id FK
        bigint assigned_by FK
        timestamptz assigned_at
        timestamptz accepted_at
        timestamptz rejected_at
        varchar rejection_reason
    }
    STATUS_HISTORY {
        bigint id PK
        bigint request_id FK
        varchar old_status
        varchar new_status
        bigint changed_by FK
        timestamptz changed_at
        varchar remarks
    }
    NOTIFICATIONS {
        bigint id PK
        bigint user_id FK
        bigint request_id FK
        varchar title
        varchar message
        boolean is_read
        timestamptz created_at
    }
    FEEDBACK {
        bigint id PK
        bigint request_id FK "unique"
        bigint user_id FK
        int rating "1 to 5"
        varchar comment
        timestamptz created_at
    }
    STAFF_SPECIALTIES {
        bigint staff_id PK, FK
        bigint category_id PK, FK
    }
```

## Design patterns

| Pattern | Where | Purpose |
|---|---|---|
| **Factory** | `RequestFactory`, `CategoryRequestRule` | Builds a request and applies a per-category rule to the severity |
| **State** | `com.campusfix.state` | Each status allows only its own actions; anything else is rejected with HTTP 409 |
| **Strategy** | `PriorityStrategy` and the resolver | Basic, severity-based or emergency priority calculation |
| **Observer** | `RequestStatusChangedEvent` and its listeners | History, notifications, assignments and metrics react to a status change independently |

Details and diagrams: [docs/architecture.md](docs/architecture.md#3-design-patterns).

## API reference

All endpoints are under the backend URL, send and return JSON, and need the header `Authorization: Bearer <token>` unless marked **Public**.
Errors use one format: `{"status": 409, "error": "Conflict", "message": "...", "timestamp": "..."}`.
Status codes: `400` invalid input, `401` missing or invalid token, `403` wrong role or not your data, `404` not found, `409` conflict (duplicate, wrong status, record still in use).

**Authentication and health**

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Create a `USER` account (201) |
| POST | `/api/auth/login` | Public | Returns a JWT token and the role |
| GET | `/api/health` | Public | Simple status response |
| GET | `/actuator/health` | Public | Health, including the database |
| GET | `/actuator/prometheus` | Public, only when exposed | Prometheus metrics (not exposed in production) |

**Maintenance requests**

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/requests` | Logged in | Submit a request (201); priority is calculated |
| GET | `/api/requests?status=` | Logged in | Own requests (user), assigned requests (technician) or all by priority (admin) |
| GET | `/api/requests/{id}` | Requester, assigned technician, admin | One request with its details |
| PUT | `/api/requests/{id}` | Requester | Edit while `SUBMITTED` |
| DELETE | `/api/requests/{id}` | Requester while `SUBMITTED`, admin any time | Delete with its history (204) |
| PUT | `/api/requests/{id}/assign` | Admin | Assign to a technician |
| POST | `/api/requests/{id}/reject` | Technician | Reject the assignment, with a reason |
| POST | `/api/requests/{id}/start` | Technician | Start work |
| POST | `/api/requests/{id}/resolve` | Technician | Record repair notes |
| POST | `/api/requests/{id}/confirm` | Requester | Confirm the fix, request becomes `CLOSED` |
| POST | `/api/requests/{id}/reopen` | Requester | Report that it is not fixed |
| POST | `/api/requests/{id}/feedback` | Requester | Rate a closed request, once (201) |
| GET | `/api/requests/{id}/feedback` | Anyone who can view the request | The rating, or 204 when none yet |

**Reference data**

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/api/categories` | Logged in | Active categories |
| GET | `/api/categories/all` | Admin | Active and inactive categories |
| GET | `/api/categories/{id}` | Logged in | One category |
| POST / PUT / DELETE | `/api/categories`, `/api/categories/{id}` | Admin | Create (201), update, delete (409 while requests use it) |
| GET | `/api/locations`, `/api/locations/{id}` | Logged in | List or read locations |
| POST / PUT / DELETE | `/api/locations`, `/api/locations/{id}` | Admin | Create (201), update, delete (409 while requests use it) |

**Users and staff**

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/api/users/me` | Logged in | The current user |
| GET | `/api/users`, `/api/users/{id}` | Admin | List or read users |
| POST | `/api/users` | Admin | Create a user with any role (201) |
| PUT | `/api/users/{id}` | Admin | Update name, phone, role, active flag |
| DELETE | `/api/users/{id}` | Admin | Delete (409 when the user has history) |
| POST | `/api/staff` | Admin | Create a maintenance technician (201) |
| GET | `/api/staff?categoryId=` | Admin | Technicians with their workload and specialties |
| GET / PUT | `/api/staff/{id}/specialties` | Admin | Read or replace the categories a technician specialises in |

**Notifications, analytics, operations**

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/api/notifications` | Logged in | Own notifications |
| GET | `/api/notifications/unread-count` | Logged in | Number of unread notifications |
| PUT | `/api/notifications/{id}/read` | Owner | Mark as read |
| GET | `/api/admin/analytics` | Admin | Numbers for the analytics screen |
| GET | `/api/admin/database` | Admin | Which database is active |

## Getting started

### Prerequisites

- Docker with Docker Compose
- Java 21 and Maven 3.9 (only to run the tests or start the API without Docker)
- Node.js 20 or newer (only for the frontend)

### 1. Start the backend and database

```bash
git clone https://github.com/TASNIM-AHMED-EVON/campusfix-backend.git
cd campusfix-backend
cp .env.example .env          # then edit .env: set JWT_SECRET, POSTGRES_PASSWORD, ADMIN_EMAIL, ADMIN_PASSWORD
docker compose up -d --build
```

Check it is running:

```bash
curl http://localhost:8081/actuator/health      # {"status":"UP", ...}
```

The API listens on **http://localhost:8081** and PostgreSQL on port **5433**. Flyway creates the tables and the four starting categories on the first start,
and the administrator from `ADMIN_EMAIL` and `ADMIN_PASSWORD` is created if it does not exist yet.

### 2. Start the frontend

```bash
git clone <campusfix-frontend repository URL>
cd campusfix-frontend
cp .env.example .env          # set VITE_API_URL=http://localhost:8081
npm install
npm run dev                   # http://localhost:5173
```

Log in with the administrator from `.env`, or register a new user. Create maintenance technicians in **Manage -> Users** (role `MAINTENANCE`).

### Run the API without Docker (optional)

```bash
docker compose up -d db
export DB_URL=jdbc:postgresql://localhost:5433/campusfix DB_USERNAME=campusfix DB_PASSWORD=<POSTGRES_PASSWORD>
export JWT_SECRET=<at least 32 characters> ADMIN_EMAIL=admin@campus.edu ADMIN_PASSWORD=<password>
mvn spring-boot:run           # http://localhost:8080
```

On Windows PowerShell use `$env:DB_URL="..."` instead of `export`.

### Stop and reset

```bash
docker compose down           # stop, keep the data
docker compose down -v        # stop and delete the database volume
```

## Configuration

The application reads everything from environment variables. Only the first three are required to start.

| Variable | Required | Default | Purpose |
|---|:-:|---|---|
| `DB_URL` | yes | | JDBC URL of the PostgreSQL database |
| `DB_USERNAME`, `DB_PASSWORD` | yes | | Database login |
| `JWT_SECRET` | yes | | Signing key, at least 32 characters. The app refuses to start without it |
| `JWT_EXPIRATION_MS` | no | `86400000` (24 hours) | Token lifetime |
| `CORS_ALLOWED_ORIGIN` | no | `http://localhost:5173` | Frontend origin(s) allowed to call the API, comma-separated |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | no | empty | Creates the first administrator on startup |
| `STANDBY_DB_URL`, `STANDBY_DB_USERNAME`, `STANDBY_DB_PASSWORD` | no | empty | Standby database for failover |
| `DB_CONNECTION_TIMEOUT_MS` | no | `10000` | How long to wait for a connection before failing over |
| `PORT` | no | `8080` | HTTP port |
| `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE` | no | `health,info` | Add `prometheus` to publish metrics |

## Testing

```bash
mvn verify                                  # everything (Docker must be running for the integration tests)
mvn test -Dtest='!*IntegrationTest'         # everything except the Docker-based tests
```

The suite has more than 500 automated tests in three layers:

| Layer | What it checks |
|---|---|
| Unit tests | Business rules, the four design patterns and the services, with mocked repositories |
| Controller tests (`@WebMvcTest`) | Status codes, validation and role checks of every endpoint |
| Integration tests (`@SpringBootTest` + Testcontainers) | The whole application on a real PostgreSQL database: the full lifecycle from register to closed, CRUD, delete conflicts, security, the many-to-many table, feedback, analytics, migrations and metrics |

More in [docs/testing.md](docs/testing.md). The frontend has its own tests (Vitest and React Testing Library).

## CI/CD

```mermaid
flowchart LR
  dev[Developer] -->|push feature branch| pr[Pull request to develop or main]
  pr --> bt

  subgraph gha[GitHub Actions - CI/CD workflow]
    bt["build-and-test<br/>mvn verify: unit, controller and<br/>PostgreSQL integration tests"]
    db["docker-build<br/>builds the Docker image"]
    dep["deploy-to-render<br/>push to main only"]
    bt --> db --> dep
  end

  rule{{"Branch ruleset<br/>both checks green and<br/>one approval from a teammate"}}
  bt -.-> rule
  db -.-> rule
  rule -->|merge| main[main branch]
  main -->|triggers| dep
  dep -->|deploy hook| render[Render builds and runs the image]
  render --> health["/actuator/health<br/>checked by the workflow and by Render"]
  netlify[Netlify] -.->|builds the frontend on every merge to main| main
```

| Stage | When | What it does |
|---|---|---|
| **build-and-test** | every push and pull request to `main` or `develop` | `mvn verify` with Java 21: all tests, including the PostgreSQL integration tests, and a check that none of them were skipped |
| **docker-build** | after build-and-test passes | Builds the same Docker image that Render runs |
| **deploy-to-render** | only for a push to `main`, after both checks pass | Calls the Render deploy hook, then waits until `/actuator/health` reports `UP` |
| **Database standby sync** | every 6 hours and on demand | Copies the primary database into the standby (see [failover](docs/database-failover.md)) |

Branch rules: nobody pushes to `main` directly. Work happens on feature branches and goes through pull requests. A pull request can only be merged when
`build-and-test` and `docker-build` are green and a teammate other than the author has approved it. Render's own auto-deploy is switched off, so a commit
reaches production only through this pipeline. The frontend repository has its own workflow (install, test, build) and Netlify deploys every merge to `main`.

## Deployment

| Part | Platform | How |
|---|---|---|
| Backend | Render, Docker | `render.yaml` blueprint; deployed by the GitHub Actions deploy hook |
| Primary database | Supabase PostgreSQL | Session pooler connection |
| Standby database | Render PostgreSQL | Refreshed every 6 hours |
| Frontend | Netlify | Builds from the frontend repository on every merge to `main` |

Step-by-step setup, environment variables, secrets, rollback and troubleshooting: **[docs/deployment.md](docs/deployment.md)**.

## Monitoring

```bash
docker compose --profile monitoring up -d --build
```

Prometheus (http://localhost:9090) scrapes the API every 15 seconds and Grafana (http://localhost:3000) shows the **CampusFix overview** dashboard:
request rate, latency percentiles, errors, JVM memory, database connections and business metrics such as requests submitted, requests by status and time to resolve.
The metrics endpoint is only exposed locally, never in production. See [docs/monitoring.md](docs/monitoring.md).

## Project structure

```text
campusfix-backend/
├── src/main/java/com/campusfix/
│   ├── controller/   REST endpoints and role rules
│   ├── service/      business rules and transactions
│   ├── dto/          request and response objects
│   ├── entity/       JPA entities
│   ├── repository/   Spring Data repositories
│   ├── factory/      Factory pattern (request creation, category rules)
│   ├── state/        State pattern (request lifecycle)
│   ├── strategy/     Strategy pattern (priority calculation)
│   ├── observer/     Observer pattern (history, notifications, metrics)
│   ├── security/     JWT service and filter
│   ├── config/       security, database failover, first admin, gauges
│   └── exception/    domain exceptions and the global handler
├── src/main/resources/
│   ├── application.yml
│   └── db/migration/ Flyway migrations V1 to V5
├── src/test/java/    unit, controller and integration tests
├── ops/monitoring/   Prometheus config, Grafana dashboard, traffic generator
├── docs/             architecture, deployment, failover, lifecycle, testing, monitoring
├── .github/workflows CI/CD and database sync workflows
├── Dockerfile        multi-stage build, runs as a non-root user
├── docker-compose.yml  database, API and the optional monitoring profile
├── render.yaml       Render blueprint
└── .env.example      template for local settings
```

## Documentation

| Document | Contents |
|---|---|
| [docs/architecture.md](docs/architecture.md) | All diagrams: system, layers, patterns, sequence, ER, roles, CI/CD |
| [docs/deployment.md](docs/deployment.md) | Deploying to Render, Supabase and Netlify, the pipeline, troubleshooting |
| [docs/request-lifecycle.md](docs/request-lifecycle.md) | Statuses, allowed actions, feedback and analytics rules |
| [docs/database-failover.md](docs/database-failover.md) | The standby database and what to do when the primary fails |
| [docs/testing.md](docs/testing.md) | The three kinds of tests and how to run them |
| [docs/monitoring.md](docs/monitoring.md) | Prometheus, Grafana and the dashboard panels |

## Team workflow

- Branches: `feature/<short-description>` from `develop`; `develop` is merged into `main` for releases.
- Commits follow [Conventional Commits](https://www.conventionalcommits.org/): `feat(api): ...`, `fix(metrics): ...`, `test: ...`, `docs: ...`.
- Every change goes through a pull request with green checks and an approval from a teammate.

| Member | Responsibility |
|---|---|
| _name_ | Tasnim Ahmed Evon |
| _name_ | S. M. Sanim |
| _name_ | Muntasir Muhammad |
