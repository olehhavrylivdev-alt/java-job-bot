---
name: stage-pr
description: Prepare a finished stage for review - the review guide, the criterion to test table and the pull request text. Use when the tasks of a stage are done or the user asks for its pull request.
---

The reader is learning this stack and will be asked to explain the code, so the pull request has to teach as well as list.

1. Run `bash scripts/check.sh` (on Windows in Git Bash, with `JAVA_HOME` set to a JDK 21) and the manual check from the specification. Report what you could not run.
2. Compare `git diff main...HEAD` with the specification. For every criterion, open the test that proves it and make sure it would fail without the code. Name any criterion without a test, and anything in the diff the specification does not ask for.
3. Write `specs/NN-name/review.md` after the model of `specs/01-skeleton/review.md`: reading order, things worth noticing, and the table of criteria with the test and the result. Write "passed" only for what you ran.
4. Set the specification status to `implemented, in review`. Only the user marks a stage as accepted.
5. Commit with the `commit` skill.
6. Show the pull request text, titled `Stage N: name`, with the sections What, How to review, Acceptance criteria and Not checked. Push and open the pull request only if the user or the task asked for it. Never merge it.
