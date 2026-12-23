# java-job-bot

A job search assistant built on Java 21, Spring Boot and the Claude API. It collects vacancies, filters them with rules, scores the rest with Claude, drafts a cover letter and lets a human decide whether to apply.

**Status:** stage 1 of 15, the project skeleton. See the [plan](docs/plan.md).

## Modules

| Module | Purpose | Port |
|---|---|---|
| `core-service` | Data and business rules, owns PostgreSQL | 8080 |
| `ai-service` | Everything that talks to Claude | 8081 |
| `contracts` | Messages shared by the two services | — |

Design and reasoning: [docs/architecture.md](docs/architecture.md).

## Run

Requirements: JDK 21 and Docker.

```powershell
docker compose up -d
```

```powershell
.\mvnw.cmd -pl core-service spring-boot:run
```

```powershell
.\mvnw.cmd -pl ai-service spring-boot:run
```

Health: <http://localhost:8080/actuator/health> and <http://localhost:8081/actuator/health>.

The defaults work without a `.env` file. To change the database port or credentials, copy `.env.example` to `.env` for Compose and set the same `DB_*` environment variables for core-service. PostgreSQL applies the database name, user and password only when it creates the volume. To change them later, run `docker compose down -v` first. It **deletes the database**.

## Test

Docker must be running: the tests start their own PostgreSQL through Testcontainers.

```powershell
.\mvnw.cmd verify
```

On Linux and macOS use `./mvnw`.

## How it is built

Spec-driven, one stage at a time: every stage starts with a specification in [`specs/`](specs/), then tests, then code.
