---
name: security-check
description: Check a change against the security risks of this project - leaked secrets and personal data, prompt injection, open endpoints, service boundaries. Use when the user asks for a security check, before the pull request of a stage, and after a change to prompts, endpoints, Telegram, MCP, logging, configuration or CI.
---

Check the whole change against `main`, committed or not, including untracked files. Report only. Fix something when the user or the calling task asks for it.

1. **Secrets.** Run `bash .claude/skills/security-check/scan-secrets.sh history`, and the same with `staged` if something is staged. Docker must be running. If a real key was already pushed, say first that it must be revoked: deleting it from Git does not help.
2. **Personal data.** The scan does not know names, phone numbers, emails or real vacancies. Look for them, and for keys, in the diff and in unstaged and untracked files, which the scan does not read. Look above all in test resources, prompts, specifications and examples. Do not open ignored files such as `.env`.
3. **Rules.** Read `.claude/rules/security.md` and compare the change with every section it touches.
4. **Boundaries.** Search the code. Each search should find nothing:
   - `com.anthropic` in Java files outside `ai-service/src/main/java/dev/jobbot/ai/claude/` and its tests
   - `jdbc`, `jpa` or `postgresql` in `ai-service/pom.xml` and its configuration
   - `anthropic`, ignoring case, in `core-service`
5. **Follow the untrusted text.** For every new input (vacancy, Telegram update, HTTP parameter, tool argument, Claude's answer) trace where it ends up: prompt, SQL, HTML, URL, log. Name the line that checks or escapes it.
6. **General review.** Run the built-in `security-review` skill for what is not specific to this project.

Report each finding with file and line, what an attacker or an accident would do with it, and the smallest fix. The author is learning, so say why it matters. Then list what you checked and found clean, and what you could not check.
