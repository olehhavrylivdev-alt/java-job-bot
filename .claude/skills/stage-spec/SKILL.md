---
name: stage-spec
description: Write the specification for the next stage of docs/plan.md and stop for approval. Use when the user asks to start, plan or specify a stage.
argument-hint: "[stage number]"
---

Write `specs/NN-name/spec.md` for stage $ARGUMENTS. If no number is given, take the first stage after the last accepted one. Write no code: a mistake costs one line in the specification and a day in the implementation.

1. Read the stage in `docs/plan.md`, the parts of `docs/architecture.md` it touches, and `specs/01-skeleton/spec.md` as the model for format and length.
2. Check that the previous stage says `Status: **accepted**`. If not, stop and say so.
3. Create the branch `stage/NN-name` from an up-to-date `main`.
4. Write these sections: Status (`draft`), Why, Acceptance criteria, Out of scope, Structure, Dependencies, Decisions, Tasks, Manual check, Understanding questions.
   - Number the criteria `AC-1`, `AC-2` and so on. Each one is something a test or a command can show to be true or false. Cover every point under "Acceptance" in the plan, including the failure cases.
   - List only dependencies this stage uses, each with its reason. Check the current version instead of remembering it.
   - Each task is one commit, with its test.
   - Under Decisions, name the alternative you rejected and why.
   - If the stage brings a new technology (Kafka, Redis, Telegram, OAuth2, MCP), add a task that writes a short `.claude/rules/<name>.md` with `paths`. Put in only what this specification decided and what is easy to get wrong.
5. List open questions with your suggested answer. Do not guess silently.
6. Stop and ask for approval. Do not commit, and do not start the first task.
