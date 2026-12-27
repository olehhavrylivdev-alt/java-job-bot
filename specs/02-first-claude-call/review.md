# 02. Review guide

## Reading order

| # | File | What to look at |
|---|---|---|
| 1 | [pom.xml](../../pom.xml), [ai-service/pom.xml](../../ai-service/pom.xml) | The SDK version lives in the parent, the module only names the library |
| 2 | [ClaudeClient.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/ClaudeClient.java), [ClaudeRequest.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/ClaudeRequest.java), [ClaudeResponse.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/ClaudeResponse.java), [ClaudeUsage.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/ClaudeUsage.java) | What the rest of the service sees. No SDK types |
| 3 | [ClaudeException.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/ClaudeException.java) | One exception, seven reasons, usage when the API answered |
| 4 | [application.yaml](../../ai-service/src/main/resources/application.yaml), [ClaudeProperties.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/ClaudeProperties.java) | Prices and limits, a `toString` without the key |
| 5 | [CostCalculator.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/CostCalculator.java) | `BigDecimal`, the higher price for long prompts |
| 6 | [ClaudeConfiguration.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/ClaudeConfiguration.java) | The one bean |
| 7 | [AnthropicClaudeClient.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/AnthropicClaudeClient.java) | In this order: constructor, `send`, `ask`, `unfinished`, `failed`, `logAnswer` |
| 8 | [FakeClaudeApi.java](../../ai-service/src/test/java/dev/jobbot/ai/claude/FakeClaudeApi.java), [AnthropicClaudeClientTest.java](../../ai-service/src/test/java/dev/jobbot/ai/claude/AnthropicClaudeClientTest.java) | A real HTTP server on localhost, the real SDK |
| 9 | [ClaudeLiveTest.java](../../ai-service/src/test/java/dev/jobbot/ai/claude/ClaudeLiveTest.java) | The only code that calls Anthropic |

## Worth noticing

- **Success is a list of one value.** Only `end_turn` with text returns. A stop reason added next year becomes `NO_ANSWER` instead of passing as a full answer.
- **The price is checked before the request.** An unpriced model would be billed and its answer thrown away, because the cost cannot be computed.
- **There is no retry loop in this code.** The SDK retries 429 and 5xx. With two retries and a 60 second timeout the three attempts can take about three minutes, and the pauses between them come on top: the SDK waits as long as the server's `Retry-After` header says, with no upper limit. Also, a timed out attempt that Claude did answer is billed again.
- **A failed answer still costs money**, so its exception carries the tokens and the cost. For a refusal the cost is an upper limit.
- **Thinking can use up the whole limit.** In the live run with a limit of 16 tokens all 16 went to thinking, so the truncated answer had no text at all.
- **`ANTHROPIC_LOG` is switched off.** The SDK reads it even without `fromEnv()`, and its debug level prints whole requests. The tests run with `ANTHROPIC_LOG=debug` (see `ai-service/pom.xml`), so removing the line turns four of them red.
- **SDK error messages can quote the response.** The log gets only the HTTP status. The exception keeps the SDK exception as its cause, so a future caller that logs the stack trace would print it: decide at stage 3.
- **Failed calls had no log line at first.** Only parsed answers were logged, while AC-11 says every response. The local review found it, and a 429 or 500 now writes a warning.
- **One rare answer writes two lines.** A response with `usage` but without `content` is logged as answered, and then as unreadable.

## Acceptance criteria

| AC | Checked by | Result |
|---|---|---|
| 1 | `returnsAllTextBlocksJoinedWithTheModelTheTokensAndTheCost` | passed |
| 2 | `CostCalculatorTest` (100,000 and 100,001 tokens), `theShippedConfigurationHoldsTheCheckedPrices` | passed |
| 3 | `aMissingKeyFailsWithoutSendingAnything`, `aModelWithoutAPriceFailsWithoutSendingAnything`, `aKeyThatCannotBeSentFailsWithoutSendingAnything` | passed |
| 4 | `aCutOffAnswerIsTruncatedAndItsTextIsNotReturned` | passed |
| 5 | `aRefusalNamesItsCategoryAndKeepsItsCost`, `aRefusalWithoutACategoryIsStillARefusal` | passed |
| 6 | `anAnswerThatDidNotEndItsTurnIsNotReturned`, `anEndedTurnWithoutTextIsNotAnAnswer` | passed |
| 7 | The cost assertions in the tests of AC 4 to 6 | passed |
| 8 | `aTemporaryFailureIsSentThreeTimesAndThenReported`, `aRateLimitThatPassesReturnsTheAnswer` | passed |
| 9 | `aRejectedRequestIsSentOnce` | passed |
| 10 | `aRefusedConnectionIsUnavailable`, `noAnswerWithinTheTimeoutIsUnavailable` | passed |
| 11 | `anAnswerWritesOneLine...`, `anAnswerThatIsNotUsableIsLoggedToo`, `anUnreadableAnswerIsLoggedWithoutItsBody`, `aFailedCallWritesOneLine...` | passed |
| 12 | `startsWithoutADatabaseAndReportsUp`, `warnsAtStartupThatTheClaudeKeyIsMissing`; the jar started without a key (warning, `UP`) | passed |
| 13 | `scripts/check.sh` with a dummy key set: green, both live tests skipped | passed without a real key |
| 13 | `ClaudeLiveTest` against the real API: an answer, and `TRUNCATED` | passed, run by hand on 26 December 2026 |

Manual check: steps 1, 2 and 4 to 6 were run (step 5 on port 18081, step 4 got `REJECTED` for a wrong key). In step 3 the logged cost matches the prices multiplied by hand, and it was **not compared** with the usage page of the Claude Console.

The manual check and the understanding questions are in [spec.md](spec.md).
