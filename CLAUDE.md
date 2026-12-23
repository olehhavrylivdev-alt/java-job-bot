# java-job-bot

Job search bot: Java 21, Spring Boot, Claude API. Read `docs/architecture.md` and `docs/plan.md` first.

## Working rules

- Work on one stage of `docs/plan.md` at a time. Do not start the next stage until the current one is accepted.
- Write `specs/NN-name/spec.md` first and wait for approval before writing code.
- Test first: write the test for an acceptance criterion, then the implementation.
- Branch `stage/NN-name`, one task per commit.
- Add a dependency only at the stage that first needs it.
- Documents, specifications, code, commit messages and README are in English.
- Commit messages are plain: no `Co-Authored-By` or other trailers.
- The repository is public. Never commit secrets or personal data: `profile.yaml`, `.env`, CVs, real vacancies.

## Build

JDK 21 is required.

```powershell
.\mvnw.cmd verify
```
