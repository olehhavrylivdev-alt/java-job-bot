# 01. Project skeleton

Status: **implemented, in review** (approved 23 December 2026)

## Why

Get an empty but real project: it builds, starts, sees the database and is checked in CI. Every later stage adds only its own idea.

## Acceptance criteria

- **AC-1.** `./mvnw verify` from the root builds the three modules and runs the tests.
- **AC-2.** After `docker compose up -d` core-service starts and `GET /actuator/health` returns `UP` including the database state.
- **AC-3.** Flyway runs `V1` on an empty database and applies nothing on the next start. Hibernate does not create the schema, it only validates it (`ddl-auto=validate`).
- **AC-4.** The integration test starts PostgreSQL through Testcontainers and does not need Compose running.
- **AC-5.** ai-service starts without a database and `GET /actuator/health` returns `UP`.
- **AC-6.** GitHub Actions runs `verify` and a secret scan on every pull request.
- **AC-7.** `.env`, `profile.yaml`, PDF files and the `data/` directory cannot be added to Git by accident.

## Out of scope

Claude, Kafka, Redis, Security, business tables. No dependencies "for the future": each one appears at the stage that first needs it.

## Structure

```
java-job-bot/
├── pom.xml                  parent: versions, shared plugins
├── contracts/               empty module with package-info for now
├── core-service/            port 8080
├── ai-service/              port 8081
├── compose.yaml             PostgreSQL
├── .github/workflows/ci.yml
├── .env.example
├── CLAUDE.md                project description and build command (working rules stay in the ignored CLAUDE.local.md)
├── docs/  specs/
└── README.md                short: what it is and how to run it
```

## Dependencies

| Module | Dependency | Why |
|---|---|---|
| both services | web, actuator | HTTP and health check |
| core-service | data-jpa, flyway, postgresql | database and migrations |
| core-service (test) | testcontainers postgresql | AC-4 |
| both (test) | spring-boot-starter-test | JUnit, Mockito, AssertJ |

## Decisions

- **The parent inherits from `spring-boot-starter-parent`.** Spring Boot manages library versions, the modules declare none.
- **`V1` creates only the `jobbot` schema.** The `vacancy` table appears at stage 5 together with the code that uses it.
- **Maven Wrapper is committed.** The build does not depend on the installed Maven.
- **The services run in UTC.** The JDBC driver sends the JVM time zone to PostgreSQL, and `postgres:18` rejects legacy names such as `Europe/Kiev`, which a Ukrainian Windows reports.
- **PostgreSQL listens on host port 5434**, because 5432 is often taken by a local installation.

- **Flyway keeps its history in `public`** (added after the first pull request review). The database user and the application schema are both called `jobbot`, and PostgreSQL searches the schema named after the user first. Without `spring.flyway.default-schema`, the second start looked for the history in `jobbot` and ran `V1` again. Later migrations name the schema explicitly (`jobbot.vacancy`).

## Tasks

1. Git, `.gitignore`, `.env.example`, `CLAUDE.md`
2. Parent POM, three modules, Maven Wrapper
3. core-service: Compose, database connection, Flyway `V1`
4. Context test on Testcontainers
5. ai-service: startup and health check
6. GitHub Actions
7. README

## Manual check

1. `docker compose up -d`, start core-service, open `http://localhost:8080/actuator/health`.
2. Stop PostgreSQL and refresh the page: the status must become `DOWN`.
3. Start PostgreSQL again and restart core-service: it must start and report `UP`.
4. Create a `.env` file and make sure `git status` does not show it.

## Understanding questions

1. How does `dependencyManagement` differ from `dependencies`?
2. How did Spring Boot know it had to create a `DataSource`?
3. What happens if an already applied migration `V1` is changed?
4. Why is `ddl-auto=update` dangerous in production?
5. Why can a test on H2 pass while the same code fails on PostgreSQL?
