---
paths:
  - "**/src/main/java/**/*.java"
---

# Java code

## Structure
- Follow the module tables in `docs/architecture.md`: one package per module, for example `dev.jobbot.ai.scoring`. Classes are package-private unless another module needs them, so the compiler keeps the modules apart.
- Only the `claude` module imports the Anthropic SDK, and only core-service opens the database. That keeps the Claude key and the database access apart; the other reasons for two services are in the same document.
- Business rules (filters, status transitions, score ranges) are plain classes without Spring, I/O or the system clock, so a unit test covers them in milliseconds.
- Use constructor injection into `final` fields, so a class can be created in a test without a Spring context.

## Data
- DTOs, Kafka events, Claude results and `@ConfigurationProperties` are records. JPA entities are classes, because Hibernate needs a no-argument constructor and mutable fields.
- Return `Optional` for "may be missing" and an empty collection for "none", never `null`. Do not use `Optional` for fields or parameters.
- Take the time from an injected `Clock` and store `Instant`. Schedules and the daily budget cannot be tested against the real clock.
- No Lombok: records cover most of it, and the rest should stay visible to a reader who is learning the stack.

## Failures
- Turn a library exception into our own at the module border and keep the cause. Callers must not depend on SDK or HTTP classes.
- Never catch an exception only to log it or to return `null` or an empty string. A lost vacancy or an empty letter looks like a normal result and nobody notices. The exception is the loop over job sources: catch there, log the source and the cause, and go on, so one failing source does not stop the other. A Kafka listener is not such a loop: let the exception out, or the message counts as processed and never reaches retry or the DLT.
- Give every outgoing call an explicit timeout. Library defaults can be minutes, and one stuck source would stop the schedule.

## Style
- Indent with 4 spaces, 8 for a continued line, and keep lines within 120 characters. No tabs and no wildcard imports.
- Order imports: static, then `java`, then everything else, with a blank line between the groups.
- Use `var` when the right side shows the type. Write the type out when a reader would have to look it up.
- Return early instead of nesting. Use a stream for a simple transformation and a loop when there are side effects or checked exceptions.
- Give a number with a meaning a name or a place in configuration: `minimumScore`, not `70`.
- Keep the diff to the task. Do not reformat or rename code around it, or the reviewer cannot see what changed.

## Comments
- Say why, not what. Comment a decision that looks strange without its reason, as in `CoreServiceApplication`.
