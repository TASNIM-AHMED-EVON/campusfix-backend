# Architecture and diagrams

All diagrams are written in [Mermaid](https://mermaid.js.org/), which GitHub draws automatically, so they stay in version control and can be edited as text.

Contents: [1. System architecture](#1-system-architecture) - [2. Backend layers](#2-backend-layers) - [3. Design patterns](#3-design-patterns) -
[4. What happens when a request is created](#4-what-happens-when-a-request-is-created) - [5. Request lifecycle](#5-request-lifecycle) -
[6. Database (ER diagram)](#6-database-er-diagram) - [7. Roles and access](#7-roles-and-access) - [8. CI/CD pipeline](#8-cicd-pipeline) -
[9. Database failover](#9-database-failover) - [10. Frontend](#10-frontend)

## 1. System architecture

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

| Part | Technology | Hosted on |
|---|---|---|
| Frontend | React 19, Vite, React Router, Axios | Netlify |
| Backend | Java 21, Spring Boot 3.5, Spring Security (JWT), Spring Data JPA | Render (Docker) |
| Database | PostgreSQL, schema managed by Flyway | Supabase (primary), Render Postgres (standby) |
| Automation | GitHub Actions: tests, image build, deploy, database copy | GitHub |
| Monitoring | Micrometer, Prometheus, Grafana | Local (docker compose) |

## 2. Backend layers

Each layer only talks to the layer below it. Controllers contain no business rules, and services contain no HTTP details.

```mermaid
flowchart TB
  client([HTTP request]) --> sec

  subgraph web[Web layer]
    sec["Security filter chain<br/>JwtAuthenticationFilter, role checks (@PreAuthorize)"]
    ctl["Controllers (com.campusfix.controller)<br/>validate input, return DTOs"]
    exh["GlobalExceptionHandler<br/>one JSON error format, correct status codes"]
  end

  subgraph logic[Business layer]
    svc["Services (com.campusfix.service)<br/>rules, transactions, access checks"]
    pat["Patterns: factory, state, strategy"]
    obs["Observers (com.campusfix.observer)<br/>history, notifications, metrics"]
  end

  subgraph data[Data layer]
    repo["Spring Data repositories"]
    ent["JPA entities"]
    fly["Flyway migrations V1 to V5"]
  end

  db[(PostgreSQL)]

  sec --> ctl --> svc
  svc --> pat
  svc -->|publishes RequestStatusChangedEvent| obs
  svc --> repo --> ent --> db
  obs --> repo
  fly -->|creates the schema at startup| db
  ctl -.-> exh
```

| Package | What it holds |
|---|---|
| `controller` | REST endpoints and `@PreAuthorize` role rules |
| `service` | Use cases: requests, assignment, lifecycle, feedback, analytics, users, staff |
| `dto` | Request and response objects, so entities never leave the service layer |
| `entity`, `repository` | JPA entities and Spring Data repositories |
| `factory`, `state`, `strategy`, `observer` | The four design patterns, see below |
| `security` | JWT creation and validation, the request filter |
| `config` | Security, database failover, clock, first-admin creation, Prometheus gauges |
| `exception` | Domain exceptions and the global handler |

## 3. Design patterns

| Pattern | Where | Why it is used |
|---|---|---|
| **Factory** | `RequestFactory` and the `CategoryRequestRule` classes | A new request is built in one place. Each category can add its own rule without touching the factory: ELECTRICAL and PLUMBING raise the severity to at least MEDIUM, NETWORK raises it to at least HIGH when 20 or more people are affected. |
| **State** | `com.campusfix.state` (`SubmittedState`, `AssignedState`, `InProgressState`, `ResolvedState`, `ClosedState`) | Every status is a class that allows only its own actions. An action that does not fit the status is rejected with HTTP 409, so there are no `if (status == ...)` chains. |
| **Strategy** | `PriorityStrategy` with `BasicPriorityStrategy`, `SeverityBasedPriorityStrategy`, `EmergencyPriorityStrategy`, chosen by `PriorityStrategyResolver` | The priority score can be calculated in different ways. A CRITICAL electrical or plumbing fault always uses the emergency strategy. Other requests use the mode set in `campusfix.priority.mode` (`BASIC` by default, or `SEVERITY`). |
| **Observer** | `RequestStatusChangedEvent` with `StatusHistoryListener`, `NotificationListener`, `AssignmentListener`, `RequestMetricsListener` | The service only announces that a status changed. History rows, notifications, assignment records and metrics are produced by independent listeners, so a new reaction is a new class. |

Other design decisions: **DTOs** keep entities out of the API, a **failover data source** switches to a standby database (section 9), and **Flyway** owns the schema while Hibernate only validates it (`ddl-auto: validate`).

## 4. What happens when a request is created

```mermaid
sequenceDiagram
  actor U as Student
  participant C as RequestController
  participant S as RequestService
  participant F as RequestFactory
  participant P as PriorityService
  participant R as Repository
  participant O as Observers

  U->>C: POST /api/requests (JWT)
  C->>C: validate the JSON body
  C->>S: create(email, dto)
  S->>F: create(dto, requester, category, location)
  F-->>S: ServiceRequest (category rule applied to the severity)
  S->>P: applyPriority(request)
  P-->>S: score and level (strategy chosen by the resolver)
  S->>R: save(request)
  S->>O: publish RequestStatusChangedEvent (null to SUBMITTED)
  O->>R: StatusHistoryListener saves the first history row
  O->>R: NotificationListener notifies every admin
  O-->>O: RequestMetricsListener counts campusfix_requests_submitted_total
  S-->>C: RequestResponse
  C-->>U: 201 Created
```

Everything after `save` runs in the same database transaction, so a failure in any observer rolls the whole request back instead of leaving half of the work done.

## 5. Request lifecycle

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

While a request is `SUBMITTED` the requester can still edit or withdraw it. After it is `CLOSED` the requester can rate it (1 to 5 stars). The rules for each status are listed in [request-lifecycle.md](request-lifecycle.md).

## 6. Database (ER diagram)

The schema is created by Flyway migrations `V1` to `V5` in `src/main/resources/db/migration`. `staff_specialties` is the many-to-many link between maintenance staff and categories.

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

Relationships in words:

| Type | Examples |
|---|---|
| One to many (1:M) | a role has many users; a user reports many requests; a request has many history rows, assignments and notifications |
| Many to one (M:1) | many requests belong to one category and one location |
| One to one (1:1) | a request has at most one feedback (`UNIQUE (request_id)`) |
| Many to many (M:M) | staff and categories, through `staff_specialties` (composite primary key, so a pair exists once) |

Constraints worth knowing: `CHECK` constraints on status, severity, priority level, `affected_people >= 1` and `rating BETWEEN 1 AND 5`;
`ON DELETE CASCADE` on `staff_specialties` and on `feedback.request_id`; every table has a primary key, which logical replication requires.

## 7. Roles and access

Public registration always creates a `USER`. Administrators create maintenance staff and other administrators.

| Action | USER (requester) | MAINTENANCE | ADMIN |
|---|:-:|:-:|:-:|
| Register, log in | yes | yes | yes |
| Submit a request | yes | yes | yes |
| See requests | their own | the ones assigned to them | all, sorted by priority |
| Edit or withdraw a request | their own, while `SUBMITTED` | no | delete any request |
| Assign a request | no | no | yes |
| Start, resolve, reject an assignment | no | the assigned requests | no |
| Confirm or reopen a resolved request | their own | no | no |
| Rate a closed request | their own, once | no | no |
| Manage categories, locations, users, staff specialties | no | no | yes |
| Analytics and database status | no | no | yes |

Enforcement: the JWT filter authenticates every `/api` call except register, login and health; `@PreAuthorize` rejects the wrong role with 403; services check ownership (for example only the requester can rate) and return 403 or 404.

## 8. CI/CD pipeline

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

Details are in [deployment.md](deployment.md#cicd-pipeline).

## 9. Database failover

```mermaid
flowchart LR
  app[Spring Boot app] -->|normal operation| primary[(Supabase - primary)]
  app -.->|only if the primary is unreachable| standby[(Render Postgres - standby)]
  gha[GitHub Actions, every 6 hours] -->|pg_dump| primary
  gha -->|restore in one transaction| standby
```

The runbook is in [database-failover.md](database-failover.md).

## 10. Frontend

The React app (repository `campusfix-frontend`) shows different pages by role.

```mermaid
flowchart TB
  login["/login and /register"] --> dash["/dashboard<br/>request list, filtered by role"]
  dash --> details["/requests/:id<br/>details, actions, feedback"]
  dash --> create["/requests/new"]
  details --> edit["/requests/:id/edit"]
  dash --> notif["/notifications"]
  dash -->|admin only| analytics["/analytics<br/>charts and staff results"]
  dash -->|admin only| manage["/manage<br/>categories, locations, users, specialties"]
```

`ProtectedRoute` redirects visitors without a token to the login page and sends users without the right role back to the dashboard. The token lives in browser storage and is added to every API call by one Axios interceptor.
