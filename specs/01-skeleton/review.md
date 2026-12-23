# 01. Review guide

## Reading order

| # | File | What to look at |
|---|---|---|
| 1 | [pom.xml](../../pom.xml) | Parent, module list, where versions come from |
| 2 | [core-service/pom.xml](../../core-service/pom.xml) | Starters. No versions anywhere |
| 3 | [CoreServiceApplication.java](../../core-service/src/main/java/dev/jobbot/core/CoreServiceApplication.java) | Entry point, UTC |
| 4 | [application.yaml](../../core-service/src/main/resources/application.yaml) | Datasource, Hikari, JPA, Actuator |
| 5 | [V1__create_jobbot_schema.sql](../../core-service/src/main/resources/db/migration/V1__create_jobbot_schema.sql) | Flyway naming convention |
| 6 | [compose.yaml](../../compose.yaml) | Port, volume, healthcheck |
| 7 | [TestcontainersConfiguration.java](../../core-service/src/test/java/dev/jobbot/core/TestcontainersConfiguration.java) | `@ServiceConnection` |
| 8 | [CoreServiceApplicationTest.java](../../core-service/src/test/java/dev/jobbot/core/CoreServiceApplicationTest.java) | What each test proves |
| 9 | [ai-service](../../ai-service) | The same skeleton without a database |
| 10 | [ci.yml](../../.github/workflows/ci.yml), [.gitignore](../../.gitignore) | Build, secret scan, what never gets committed |

## Worth noticing

- **Spring Boot 4 has a starter per technology** (`spring-boot-starter-webmvc`, `spring-boot-starter-flyway`). Most examples online still show the Boot 3 names.
- **Testcontainers 2 renamed things:** the artifact is `testcontainers-postgresql`, the class is `org.testcontainers.postgresql.PostgreSQLContainer`.
- **Time zone.** The first test run failed with `invalid value for parameter "TimeZone": "Europe/Kiev"`. The JDBC driver sends the JVM zone to the server, and `postgres:18` does not know the legacy name. Services call `TimeZone.setDefault(UTC)`, tests get `-Duser.timezone=UTC` through `argLine`.
- **`ddl-auto=validate` has nothing to validate yet.** It starts to matter at stage 5 with the first entity. Until then a test only checks that the setting is still `validate`.
- **The application started only once.** The automated pull request review found that the second start failed with `schema "jobbot" already exists`. The tests passed because Testcontainers used the user `test` and migrated once, and the manual check never restarted the application. See the Flyway decision in [spec.md](spec.md).
- **The ai-service test never failed first:** Actuator defaults already satisfy AC-5. It guards the criterion when dependencies are added.

## Acceptance criteria

| AC | Checked by | Result |
|---|---|---|
| 1 | `mvnw clean verify` | passed locally |
| 2 | `healthIsUpAndIncludesTheDatabase`, manual run against Compose (200 `UP`, database stopped: 503 `DOWN`) | passed |
| 3 | `flywayAppliesTheFirstMigration`, `aSecondMigrationRunAppliesNothing`, `hibernateOnlyValidatesTheSchema`; three starts in a row against one database | passed |
| 4 | Tests passed with Compose down | passed |
| 5 | `startsWithoutADatabaseAndReportsUp` | passed |
| 6 | `.github/workflows/ci.yml`: `build` and `secret-scan` on [pull request #1](https://github.com/olehhavrylivdev-alt/java-job-bot/pull/1) | passed |
| 7 | Created `.env`, `profile.yaml`, a PDF and `data/jobs.db`; `git status` showed none. `CV.PDF` checked with `git -c core.ignorecase=false check-ignore` | passed |

The manual check and the understanding questions are in [spec.md](spec.md).
