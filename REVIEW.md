# Review instructions

## What "important" means here

Mark a finding important only if it can cause one of these:

- Personal data or a secret gets into the repository or a log. The repository is public.
- A vacancy is lost, processed twice or paid for twice.
- Vacancy text, which strangers write, can change what Claude is told to do.
- The bot applies or sends something without a person deciding.
- An acceptance criterion of the stage specification is not implemented or has no test.
- A check gets weaker: a test deleted or loosened, or a rule removed from `.gitignore`, `scripts/check.sh`, CI or `.claude/`.
- A migration that is already on `main` is changed, renamed or deleted, or the mapping of an entity changes without a migration.
- The application does not start, or does not start a second time.
- The code gives a wrong result or fails at runtime for realistic input.

Everything else is a nit.

## Evidence

Every finding names a file and line and says what goes wrong with which input. Read the code before claiming how it behaves; a guess from a name is not a finding. Do not prove a delay by waiting for it: judge timeouts, retries and pauses from the code, or set them to about a second in a probe. The author is learning this stack, so add why it matters.

## Skip

CI already fails on these, so do not report them: compile errors, failing tests and tracked files that `.gitignore` covers. Do report keys, tokens and personal data: CI sees them only after the push, when they are already public.

Do not comment on formatting or naming taste.

## Nits

Report at most five. If there are more, give the number of the rest in the summary.
