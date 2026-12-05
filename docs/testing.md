# Testing

CampusFix has three kinds of tests. `mvn verify` runs all of them, and so does the CI workflow on every pull request.

| Kind | Where | What it checks | Needs Docker |
|---|---|---|---|
| Unit tests | `service`, `factory`, `state`, `observer`, `config` | Business rules, design patterns and services with mocked repositories | No |
| Controller tests (`@WebMvcTest`) | `controller` | HTTP status codes, validation and role checks for one controller at a time | No |
| Integration tests (`@SpringBootTest`) | `integration` | The whole application against a real PostgreSQL database | Yes |

## Integration tests

The integration tests start the full application and a PostgreSQL 16 container (Testcontainers). Flyway applies all migrations, Hibernate validates the entities against the real schema, and requests go through the real security filter chain with real JWT tokens. They check what mocks cannot, for example:

- the whole lifecycle: register, login, create, assign, start, resolve, confirm, closed (`RequestLifecycleIntegrationTest`)
- create, read, update and delete for categories, locations, users and requests, including the `409` answer when a foreign key blocks a delete (`CrudIntegrationTest`)
- the staff and category many-to-many table (`StaffSpecialtiesIntegrationTest`)
- role-based access control and authentication (`SecurityIntegrationTest`)
- the migrations, seed data and database constraints (`DatabaseSchemaIntegrationTest`)

All integration test classes share one database container and one Spring context, so each test creates its own uniquely named users and locations instead of cleaning up.

### Running them

Docker must be running (Docker Desktop on Windows or macOS, the Docker service on Linux).

```bash
mvn verify                                   # everything
mvn test -Dtest='*IntegrationTest'           # only the integration tests
mvn test -Dtest='!*IntegrationTest'          # everything except them (no Docker needed)
```

Without Docker the integration tests are skipped, not failed, so a laptop without Docker can still run the other tests.
In CI a step checks that none of them were skipped.

Testcontainers is pinned to 1.21.4 in `pom.xml`. Older versions cannot talk to current Docker engines and fail with `client version 1.32 is too old`.
