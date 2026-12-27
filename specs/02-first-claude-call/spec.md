# 02. First Claude call

Status: **accepted** (approved 24 December, accepted 26 December 2026)

API facts, prices and versions below were checked in the official documentation on 23 December 2026.

## Why

Make ai-service able to ask Claude one question and get back either a complete answer with its price, or a clear error. Scoring (stage 3), letters (stage 8) and the assistant (stage 11) all go through this one place, so none of them has to think about SDK types, retries or half-finished answers.

## Acceptance criteria

The answer:

- **AC-1.** A response that ends with `end_turn` comes back with its text, the model, the input and output token counts and the cost in USD. The text is all `text` blocks joined in order. `thinking` blocks are skipped.
- **AC-2.** The cost is input tokens × input price + output tokens × output price, with the prices per million tokens taken from configuration. On Haiku 5.5 a request with more than 100,000 input tokens uses the higher pair of prices, and one with exactly 100,000 does not. Thinking tokens are already part of the output tokens and are not added again.
- **AC-3.** A missing API key, or a model without configured prices, fails with `ClaudeException` (`NOT_CONFIGURED`) and sends no request.

Answers that must not pass as success:

- **AC-4.** `max_tokens` and `model_context_window_exceeded` give `TRUNCATED`. The partial text is not returned.
- **AC-5.** `refusal` gives `REFUSED`, and the error names the refusal category when the API sends one.
- **AC-6.** Every other stop reason, including one the SDK does not know, and an `end_turn` without text give `NO_ANSWER`.
- **AC-7.** The exceptions of AC-4 to AC-6 carry the token counts and the cost computed from them. A truncated answer is always paid for and a refusal often is. Some refusals are free and no field says which, so the cost of a refusal is an upper limit.

Failed calls:

- **AC-8.** The SDK retries 429 and 5xx (529 included). With `max-retries: 2` the server receives three requests and the caller gets one `ClaudeException`: `RATE_LIMITED` for 429, `UNAVAILABLE` for 5xx, with the SDK exception as the cause. A 429 followed by a 200 returns the answer.
- **AC-9.** A 400 or 401 is sent once and gives `REJECTED`.
- **AC-10.** A refused connection, or no answer within the configured timeout, gives `UNAVAILABLE`.

The service:

- **AC-11.** Every response from the API, usable or not, writes one log line: message id, model, stop reason, input, output and thinking tokens, cost, duration. No log line contains the instructions, the user message, the answer or the key.
- **AC-12.** ai-service starts without a key, logs a warning and reports `UP`.
- **AC-13.** `./mvnw verify` passes without a key and sends nothing to Anthropic. The live test is reported as skipped, also when `ANTHROPIC_API_KEY` is set. With `JOBBOT_LIVE_TEST=true` and a key it gets a real answer, and a second call that asks for a long answer with a very small `maxTokens` gets `TRUNCATED`.

## Out of scope

- Structured outputs, prompt files, the profile, scoring and any HTTP endpoint (stage 3).
- Prompt caching and its prices, the `effort` setting (stage 4). No request sets `cache_control`, so the cache counters stay zero.
- Streaming, tools, conversations with more than one user message.
- A fallback to another model after a refusal.
- The daily budget, the cache in Redis and Kafka (stage 7). Metrics (stage 14).

## Structure

```
ai-service/src/main/java/dev/jobbot/ai/claude/
├── ClaudeClient.java           public interface: ClaudeResponse send(ClaudeRequest)
├── ClaudeRequest.java          public record: model, system, userMessage, maxTokens
├── ClaudeResponse.java         public record: text, model, usage
├── ClaudeUsage.java            public record: inputTokens, outputTokens, thinkingTokens, costUsd
├── ClaudeException.java        public: reason, usage (only when there was a response), cause
├── AnthropicClaudeClient.java  the implementation: SDK call, stop reason, errors, log line
├── CostCalculator.java         plain class: tokens and prices to USD
├── ClaudeProperties.java       record bound to jobbot.claude.*
└── ClaudeConfiguration.java    creates the beans
```

Only the five public types are visible outside the package, and none of them uses an SDK type.

Configuration in `application.yaml`:

```yaml
jobbot:
  claude:
    api-key: ${ANTHROPIC_API_KEY:}
    base-url: https://api.anthropic.com
    timeout: 60s
    max-retries: 2
    models:                      # USD per million tokens, checked 23 December 2026
      claude-haiku-5-5:
        input: 0.10
        output: 0.50
        long-prompt: { above-tokens: 100000, input: 0.50, output: 2.50 }
      claude-sonnet-5-6:
        input: 2.00
        output: 10.00
```

## Errors

| What happened | `reason` | Worth retrying later |
|---|---|---|
| No key, or no prices for the model | `NOT_CONFIGURED` | no |
| `max_tokens`, `model_context_window_exceeded` | `TRUNCATED` | no, raise the limit |
| `refusal` | `REFUSED` | no |
| Another stop reason, no text, an answer the SDK cannot read | `NO_ANSWER` | maybe |
| 429 after the retries | `RATE_LIMITED` | yes |
| 408, 409, 5xx, network or timeout after the retries | `UNAVAILABLE` | yes |
| Any other 4xx | `REJECTED` | no |

The last column is advice for stage 7. Nothing in this stage acts on it.

## Dependencies

| Module | Dependency | Why |
|---|---|---|
| ai-service | `com.anthropic:anthropic-java:3.27.0` | the official SDK: request and response types, retries, typed errors |

Spring Boot does not manage this library, so the parent POM declares its version and the module does not. The SDK uses Jackson 2 and Spring Boot 4.2 uses Jackson 3. They have different package names and can live side by side. Boot raises the SDK's Jackson 2 to 2.21.9, which is above the SDK's minimum of 2.13.4.

No test dependency is added. The tests run a small HTTP server from the JDK (`com.sun.net.httpserver`) on localhost, and `spring-boot-starter-webmvc-test` already brings what is needed to check the log.

## Decisions

- **Only `end_turn` is success.** A list of accepted values, not a list of rejected ones: a stop reason added next year fails loudly instead of passing as a full answer. Rejected: checking only `max_tokens` and `refusal`.
- **One `ClaudeException` with a `reason`.** A caller catches one type and switches on the reason. Rejected: a class per failure, which is six or seven classes for a caller that mostly asks "retry or not".
- **Tests talk to a fake HTTP server, not to a mock of the SDK.** The real SDK parses the JSON and does the retries, so AC-8 tests what will happen in production. Rejected: mocking SDK classes (it would test our guess about the SDK) and WireMock (a dependency for a few canned responses).
- **The key is passed to the SDK explicitly, not through `fromEnv()`.** `fromEnv()` can also pick up a CLI sign-in stored on the machine and bill another organization without anyone noticing.
- **The service starts without a key.** CI and the health check test from stage 1 need no secret. Rejected: failing at startup.
- **Prices live in configuration.** They change without the code changing. A model without prices is refused before the call, so no paid call has an unknown cost.
- **The caller names the model and `maxTokens`.** Scoring and letters need different ones. `thinking` and `effort` are not sent, so the model uses its defaults. Haiku 5.5 may then think before it answers. The thinking counts toward `maxTokens` and is billed as output.
- **`system` and `userMessage` are separate fields.** Instructions and untrusted vacancy text must never be glued into one string. Stage 3 builds on this.
- **60 seconds per attempt, two retries.** The SDK's default timeout is 10 minutes. The three attempts now take about three minutes at most, but the pauses between them come on top: the SDK waits as long as the server's `Retry-After` header says, with no upper limit. Stage 7 has to allow for that. The known cost: if a request times out after Claude has already answered, the retry is billed again.
- **No streaming.** The answers here are short and nobody watches them appear.

## Questions settled at approval

| Question | Answer |
|---|---|
| Is the higher price for long Haiku prompts worth the code? The bot's prompts are a few thousand tokens. | Yes. It is a few lines, and without it the cost would be five times too low with nothing to show it. |
| Should a refusal by Sonnet 5.6 be retried on another model? The API can do this itself (beta); Haiku 5.5 has no such option. | Not now. Report `REFUSED`, and decide at stage 8, when letters start using Sonnet. |

## Tasks

1. `ClaudeProperties` and `CostCalculator` (AC-2).
2. The SDK dependency, the public types and `AnthropicClaudeClient` for a successful answer, against the fake server (AC-1).
3. Configuration and beans, the missing key and unknown model, startup without a key (AC-3, AC-12).
4. Stop reasons (AC-4 to AC-7).
5. HTTP errors, retries and timeout (AC-8 to AC-10).
6. The log line (AC-11).
7. The live test, and README: how to set the key and run it (AC-13).

## Manual check

You need a Claude API key with a small monthly spend limit. Never put it in a file of the repository or in a chat.

1. Run `.\mvnw.cmd verify` without a key: the build is green and the live test is skipped.
2. In your own terminal set the key. Run the command exactly as it is and paste the key when it asks: what you paste is not shown and does not get into the command history.

   ```powershell
   $env:ANTHROPIC_API_KEY = [System.Net.NetworkCredential]::new('', (Read-Host "Claude API key" -AsSecureString)).Password
   ```

   ```powershell
   $env:JOBBOT_LIVE_TEST = "true"
   ```

   ```powershell
   .\mvnw.cmd -pl ai-service test "-Dtest=ClaudeLiveTest"
   ```

3. Find the log line. Multiply the tokens by the prices yourself and compare with the logged cost, then with the usage page of the Claude Console.
4. Set the key to a wrong value and run the live test again: it fails with `REJECTED` (401).
5. Remove the key (`Remove-Item Env:ANTHROPIC_API_KEY`), start ai-service and open `http://localhost:8081/actuator/health`: the log has a warning and the status is `UP`.
6. Run `git grep -l "import com.anthropic" -- ai-service`: every file it lists is in the `claude` package.

## Understanding questions

1. What is a token, and why are input and output priced separately?
2. Which `stop_reason` values exist, and why is only `end_turn` treated as success here?
3. Why is a response a list of blocks and not a string? What breaks if the code reads the first block?
4. Why put an interface over the SDK?
5. Why can a call that ends in an exception still cost money?
6. Which failures does the SDK retry, and why is retrying a 400 pointless?
