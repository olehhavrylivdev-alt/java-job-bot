---
paths:
  - "**/src/test/**/*"
---

# Tests

## Which kind
- Start with a plain JUnit test without Spring. Use `@SpringBootTest` only for what Spring itself does (wiring, configuration, HTTP, the database), because each new context costs seconds on every build.
- Database tests run on PostgreSQL through `TestcontainersConfiguration`, never on H2. H2 accepts SQL that PostgreSQL rejects, and the reverse.
- Tests that run in `mvnw verify` never call Claude, a job site or Telegram. Replace our own interface with a fake, and test parsers on saved pages. Network tests are slow, cost money and fail for reasons outside the code.
- A live test against Claude is separate: off by default and started by hand with a real key.
- End class names with `Test`. Maven runs `*Test` here and silently skips names such as `ScoringIT`.

## How to write one
- Write the test first and see it fail for the expected reason. A test that never failed may be checking nothing.
- Name the method after the behaviour, like `aSecondMigrationRunAppliesNothing`, so a red build explains itself.
- Test one behaviour per method, with arrange, act and assert separated by blank lines. Use AssertJ, and assert on values, not only `isNotNull()`.
- Cover the borders and the failure path as well as the happy one: 0, 100 and 101 for a score, a truncated answer, an empty list.
- Use `@ParameterizedTest` when only the data changes, such as filter rules.
- Mock only our own interfaces. Use `verify(...)` only when the call is the result, such as "one event delivered twice leads to one Claude call". Otherwise every refactoring breaks the test.
- No `Thread.sleep`, and no dependence on test order or today's date. Those tests fail at random, and people stop trusting a red build.

## Data
- Test data is invented: fictional people, `example.com`, synthetic vacancies. The repository is public, and history keeps what is deleted later.

## When a test fails
- Do not delete, disable or loosen a test to get a green build. If the test is wrong, change the specification first and say so in the pull request.
