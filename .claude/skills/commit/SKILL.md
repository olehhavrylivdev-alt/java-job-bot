---
name: commit
description: Check, review and commit the current changes with a message in this repository's style. Use whenever the user asks to commit, or a task needs a commit.
---

Commit one finished task. Do not push: the repository is public, and a push cannot be taken back.

1. **Look.** Run `git status` and `git diff HEAD`. On `main`, create a branch first: `stage/NN-name` for a stage, `chore/name` for anything else. If the changes hold two separate tasks, make two commits, so each one can be reviewed and reverted alone.
2. **Stage by name.** Use `git add <path>`, not `git add .` or `-f`, so nothing private or accidental gets in. Staging comes before the review because new files are otherwise missing from the diff. To unstage, use `git reset -- <path>`; `git restore` is denied because it can also discard work.
3. **Check.** Run `bash scripts/check.sh`. On Windows run it in Git Bash with `JAVA_HOME` set to a JDK 21. If it fails, fix the cause or report it. Do not commit.
4. **Review.** Run `bash .claude/skills/security-check/scan-secrets.sh staged`: CI finds a key only after the push, when it is already public. Read `git diff --cached` for real names, phone numbers, emails, vacancies and keys. Then run the `code-review` skill on the staged changes and resolve the findings. If you changed anything, stage it, repeat step 3, then run the scan and read the diff again: what was scanned must be what gets committed.
5. **Commit** and show the user `git log -1 --stat`.

## Message

- Subject: English, imperative, starts with a capital letter, no full stop, about 50 characters and at most 72.
- Say what changes for the project, not which files were touched. No prefixes such as `feat:` or `[stage 2]`, because the history has none.
- Add a body only when the reason is not obvious, mainly for bug fixes: what went wrong, why, and why this fix. Wrap it at 72 characters.
- No `Co-Authored-By`, "Generated with" or other trailers. `docs/plan.md` asks for plain messages.

Good subjects from this repository:

    Fix the second start of core-service
    Test that Hibernate only validates the schema
    Ignore PDF files whatever the case of the extension

Not like this:

    feat(core): update files      a prefix, and says nothing
    Fixed bug.                    past tense, full stop, which bug?
    Add filter and fix Kafka      two commits
