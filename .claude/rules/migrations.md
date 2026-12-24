---
paths:
  - "**/db/migration/**"
  - "core-service/src/main/java/**/vacancy/**/*.java"
  - "core-service/src/main/java/**/outbox/**/*.java"
---

# Database and migrations

## Files
- Flyway owns the schema and Hibernate only validates it. A new or changed `@Entity` and its migration go into the same commit.
- Name the file `V<next number>__what_it_does.sql`, with two underscores. Take the number after the highest one on `main`, not only on this branch.
- Never change, rename or delete a migration that is on `main`. Flyway stores its checksum, so a database that already ran it refuses to start. The tests do not notice, because they start from an empty database. Fix a mistake with a new migration.
- A migration that exists only on this branch may still change, but then the local database has the old version. Recreating it deletes its data, so leave that to the user.

## SQL
- Write the schema out: `jobbot.vacancy`, not `vacancy`. The user and the schema share a name, and that already broke the second start once.
- Put what must always hold into the database: `not null`, `unique`, `check`, foreign keys. Two threads can both pass an `if exists` check in Java, and only the unique key on `(source, external_id)` stops the second one.
- Use `timestamptz` for an `Instant`, `text` for strings without a real length limit and `jsonb` for raw source data.
- Think of a table that already has rows. A new `not null` column needs a default, or three steps: add it, fill it, then add the constraint. An empty test database hides this mistake.
- No real vacancies or personal data in a migration. The repository is public.

## Tests
- `ddl-auto: validate` checks that tables and columns exist with matching types. It does not check unique keys, `not null` or indexes, so a constraint the business relies on needs its own test.
