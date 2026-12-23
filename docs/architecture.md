# java-job-bot architecture

The bot collects vacancies, drops the irrelevant ones with rules, scores the rest with Claude, writes a cover letter and shows a card in Telegram. A human always decides whether to apply.

It is a Java rewrite of an earlier Node.js `job-bot`. That bot's database for 15–23 December 2026 gave the figures behind the decisions below:

| Fact from the old database | What follows from it |
|---|---|
| 1141 vacancies, 245 reached Claude | The cheap rule filter removes almost 80 % of calls. It stays in front of the AI |
| 5 of 1107 vacancies with a description had an email | Sending letters by email is not ported. The bot prepares the letter, a person applies |
| 3 of 19 scored vacancies that were applied to anyway were below the threshold of 70 | The model errs towards rejection. A quality check set (eval) is needed |
| Djinni and DOU serve vacancies over plain HTTP | No browser (Playwright) is needed, an HTTP client and jsoup are enough |

## Components

```mermaid
flowchart LR
  DOU[DOU RSS] --> COL
  DJ[Djinni HTML] --> COL
  subgraph core[core-service]
    COL[collector] --> FIL[filter] --> VAC[vacancy + outbox]
    TG[telegram]
    API[REST API]
    MCP[MCP server]
  end
  VAC --> PG[(PostgreSQL)]
  VAC -- scoring / letter requested --> K{{Kafka}}
  K --> AI
  subgraph ais[ai-service]
    AI[scoring · letter · assistant]
  end
  AI --> R[(Redis)]
  AI --> CL[Claude API]
  AI -- scored / drafted --> K
  K --> VAC
  AI -. tools, REST + JWT .-> API
  TG <--> U((User))
  CC[Claude Code] --> MCP
  TG --> S3[(S3: CV PDF)]
```

### core-service: data and business rules

| Module | Responsibility |
|---|---|
| `collector` | `VacancySource` interface and the DOU and Djinni implementations. Runs on a schedule |
| `filter` | Rules without AI: stop words, required words, location (Lviv or remote) |
| `vacancy` | Vacancy, application statuses, allowed transitions between them. The only owner of PostgreSQL |
| `outbox` | Reliable publishing of events to Kafka |
| `telegram` | Cards, buttons, questions to the assistant |
| `api`, `mcp` | REST for people and ai-service, MCP for Claude Code |

### ai-service: everything about Claude

| Module | Responsibility |
|---|---|
| `claude` | The only place that calls the Anthropic SDK: timeouts, errors, `stop_reason`, token accounting |
| `prompt` | Prompts as versioned files (`score-v1.md`), not strings in code |
| `scoring` | A 0–100 score as a typed Java `record` |
| `letter` | The letter, rule checks in code, one attempt to fix |
| `assistant` | Tool use loop: answers questions about vacancies |
| `eval` | Prompt quality check on labelled vacancies |

### contracts: shared Maven module

Kafka event `record`s only. No business logic.

## Why two services

A monolith would be enough for a single-user bot. The split is made here for these reasons:

- **Different failures.** Claude answers in seconds, has rate limits and can be unavailable. Collecting vacancies does not stop because of that: events wait in Kafka.
- **Secrets.** Only ai-service knows the Claude key, only core-service has access to the database.
- **Reprocessing.** A new prompt can be run over old vacancies without touching the collector.

There is deliberately no third service: the collector shares data with the vacancy module, and splitting them would only add a network between them.

## The path of one vacancy

1. `collector` finds a vacancy. The unique key `(source, external_id)` rejects duplicates.
2. `filter` rejects it with a reason or passes it on.
3. The vacancy and the `vacancy.scoring.requested` event are saved in one transaction (outbox).
4. ai-service checks the cache and the daily budget in Redis, calls Claude, publishes `vacancy.scored`.
5. Score of 70 or more: core-service orders a letter with `letter.requested` and receives `letter.drafted`.
6. A card arrives in Telegram: "Applied", "Another letter", "CV", "Skip".

The Kafka message key is `vacancyId`, so the events of one vacancy stay in order.

## Where the AI is and what it teaches

| Claude capability | Where it is used | Stage |
|---|---|---|
| Messages API, tokens, `stop_reason`, errors | `claude` module | 2 |
| Structured outputs (Java `record` → JSON Schema) | Scoring | 3 |
| Protection against prompt injection | Vacancy text as untrusted data | 3 |
| Evals, `effort`, prompt caching | Choosing the prompt and model by numbers | 4 |
| Text generation with checks in code | Cover letter | 8 |
| Tool use (manual loop) | Assistant in Telegram | 11 |
| MCP server | Access to the bot from Claude Code | 12 |
| Message Batches | Rescoring old vacancies at half price | 13 |

**Models.** The same split as in the old bot: bulk scoring on `claude-haiku-5-5` ($0.10 / $0.50 per 1M tokens), letters and the assistant on `claude-sonnet-5-6` ($2 / $10). Model names live in configuration, and the eval at stage 4 shows whether Haiku is good enough.

**Why the official Anthropic Java SDK and not Spring AI.** Spring AI hides exactly the parts this project is meant to show: response content blocks, `stop_reason`, the tool loop. Spring AI is used only for the MCP server, where it provides a ready transport and annotations.

## Technology choices

### Used

| Technology | Why here |
|---|---|
| Java 21, Spring Boot 4.2 | Foundation. `record`, sealed types, virtual threads for waiting on HTTP |
| PostgreSQL, JPA/Hibernate, Flyway | Vacancies, statuses, outbox, migrations |
| Apache Kafka | Queue between the services, retry, DLT, replay |
| Redis | Score cache and daily token budget. ai-service has no database of its own |
| Spring Security, OAuth2, JWT | REST and MCP. Keycloak issues tokens, ai-service uses client credentials |
| AWS S3 | CV PDF: a container's file system is temporary |
| MCP, prompt engineering, LLM | See the table above |
| Swagger | REST API description |
| JUnit, Mockito, Testcontainers | Tests against real PostgreSQL, Kafka, Redis |
| Docker, Docker Compose, Kubernetes | One-command local run, manifests for a local cluster |
| CI/CD, Git, Maven | GitHub Actions: build, tests, images |

### Deliberately not used

| Technology | Reason |
|---|---|
| Kafka Streams | The funnel and the costs are one `GROUP BY` in PostgreSQL |
| MongoDB, Oracle, MySQL | A second database without a separate need. Raw data goes into `jsonb` |
| SNS, SQS | Would duplicate Kafka |
| Lambda, ECS | Permanently billed infrastructure for one user. The images are ready for ECS |
| JMS, JNDI, WebLogic, JBoss | There is no application server |
| Jenkins | The code is on GitHub, so GitHub Actions |
| Gradle | One build tool is enough |
| Kibana | Stage 14 uses Grafana: token and cost metrics matter more than log search |

## Versions (checked 23 December 2026)

| Library | Version |
|---|---|
| Spring Boot | 4.2.1 (brings Kafka client 4.4.0, Flyway 12.11, Hibernate 7.4, Testcontainers 2.0.5) |
| anthropic-java | 3.27.0 |
| Spring AI (MCP server only) | 2.1.1, compatibility with Boot 4.2 is checked at stage 12 |
| AWS SDK v2 | 2.61.6 |
| Adobe S3Mock | 5.2.3, because LocalStack now requires a token even for the free image |
| jsoup | 1.24.1 |
| springdoc-openapi | 3.3.0 |

## Public repository

These never go into Git: `profile.yaml`, `.env`, the CV PDF, the photo, the database, real vacancies used for evals. The repository holds `profile.example.yaml` with a fictional person and a few synthetic vacancies. CI scans commits for secrets. Files from the old `job-bot` are not copied whole: they contain a phone number, an email address and the application history.
