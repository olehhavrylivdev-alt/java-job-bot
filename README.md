# java-job-bot

A job search assistant built on Java 21, Spring Boot and the Claude API. It collects vacancies, filters them with rules, scores the rest with Claude, drafts a cover letter and lets a human decide whether to apply.

**Status:** stage 3 of 15, vacancy scoring. See the [plan](docs/plan.md).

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

## Claude API key

ai-service starts without a key, and then every call to Claude fails. To give it one, set `ANTHROPIC_API_KEY` in the terminal that starts it. Use a key with a small monthly spend limit, and never put it in a file of the repository.

Run this command exactly as it is, and paste the key when it asks. What you paste is not shown and does not get into the command history:

```powershell
$env:ANTHROPIC_API_KEY = [System.Net.NetworkCredential]::new('', (Read-Host "Claude API key" -AsSecureString)).Password
```

A sign-in made with `ant auth login` is not used, on purpose: the service takes only the key you gave it.

## Score a vacancy

Copy `profile.example.yaml` to `profile.yaml` and describe yourself. Git ignores the copy. Leave out names and contacts: the profile is sent to Claude. To keep the file elsewhere, set `JOBBOT_PROFILE` to its path.

With the key set, start ai-service and send it a vacancy. The call costs money. The endpoint is temporary, has no login and listens on this computer only.

```powershell
$body = @{ title = "Junior Java developer"; company = "Example Ltd"; location = "Remote"; description = "Spring Boot, PostgreSQL, one year of experience." } | ConvertTo-Json
```

```powershell
$answer = Invoke-WebRequest http://127.0.0.1:8081/api/scoring/preview -UseBasicParsing -Method Post -ContentType "application/json; charset=utf-8" -Body ([Text.Encoding]::UTF8.GetBytes($body))
```

The reasons are in Ukrainian, and Windows PowerShell reads the answer in the wrong encoding unless told otherwise:

```powershell
[Text.Encoding]::UTF8.GetString($answer.RawContentStream.ToArray())
```

### Live test

It calls the real API, so it costs money (well under one cent) and runs only when asked. In the same terminal:

```powershell
$env:JOBBOT_LIVE_TEST = "true"
```

```powershell
.\mvnw.cmd -pl ai-service test "-Dtest=*LiveTest"
```

Then switch it off again, or every later `verify` in that terminal pays for it too:

```powershell
Remove-Item Env:JOBBOT_LIVE_TEST
```

## How it is built

Spec-driven, one stage at a time: every stage starts with a specification in [`specs/`](specs/), then tests, then code.
