---
name: verify
description: Prove that a change works by running the tests, starting both services for real and reviewing the diff. Use when asked to verify or check a change, and before calling a task done.
---

Run all the steps in order. Tests alone missed that core-service could not start a second time.

1. **Tests.** `bash scripts/check.sh`. On Windows run it in Git Bash with `JAVA_HOME` set to a JDK 21. If it fails, fix the cause and start again. Do not go on.
2. **Run the application.** `bash .claude/skills/verify/run.sh`, with the same `JAVA_HOME`. It starts PostgreSQL and both services from the jars of step 1, restarts core-service and stops everything it started. Logs are in `<module>/target/verify.log`.
3. **Try the change itself.** Health checks do not show that new behaviour works. The services stop when step 2 ends, so pass the manual check of the stage specification to it as a command, for example `bash .claude/skills/verify/run.sh curl -fsS http://localhost:18080/actuator/health`. If there is nothing to try, say so.
4. **Review.** Run the `code-review` skill on the whole change against `main`, committed or not, including untracked files. Tell it to follow `REVIEW.md`. If it finds something important, fix it and repeat from step 1, at most three times. Report what is still open.
5. **Report** the result of each step with what you saw, and name what you could not check. A step you did not run is not passed.
