---
paths:
  - "ai-service/**"
---

# Calling Claude

## Before writing code
- Load the `claude-api` skill, or read the official documentation, for models, prices, parameters and stop reasons. Do not write them from memory: they change between versions.
- Use the official `anthropic-java` SDK, not Spring AI. `docs/architecture.md` says why.

## A call
- Model names, prices, timeouts and limits live in configuration. Every request sets a limit on output tokens, and a loop also has a limit on steps.
- Decide by `stop_reason` before reading the text, and list the values you accept. Everything else is an error, including a value the SDK does not know. A truncated letter otherwise looks like a finished one.
- The response is a list of blocks. Select them by type and never take the first one blindly.
- Record tokens and cost for failed answers too, because most of them are billed.
- The SDK already retries 429 and 5xx. Do not add a retry loop around it in code, since the attempts multiply. Kafka redelivery from stage 7 is the one exception, with few attempts and a backoff: it saves a vacancy during a longer outage.

## Prompts and answers
- A prompt is a versioned file such as `score-v1.md`. From stage 4 on, a changed prompt is a new version and the eval compares the two. A prompt that reads better can score worse.
- Instructions go into `system`, and vacancy text goes into the user message with clear borders around it.
- Get typed answers through structured outputs, not regular expressions. The schema guarantees the shape, not the meaning, so check ranges such as 0–100 in code.
- What code can check, code checks: length, language, forbidden phrases. Do not ask the model to check itself.
