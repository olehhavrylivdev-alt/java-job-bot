# 03. Review guide

## Reading order

| # | File | What to look at |
|---|---|---|
| 1 | [application.yaml](../../ai-service/src/main/resources/application.yaml), [profile.example.yaml](../../profile.example.yaml) | Model, limits, the threshold, localhost, what a profile holds |
| 2 | [score-v1.md](../../ai-service/src/main/resources/prompts/score-v1.md) | The task, the scale, and that the vacancy is data |
| 3 | [ClaudeClient.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/ClaudeClient.java), [ClaudeTypedResponse.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/ClaudeTypedResponse.java) | The second `send`: a record in, the same record out |
| 4 | [AnthropicClaudeClient.java](../../ai-service/src/main/java/dev/jobbot/ai/claude/AnthropicClaudeClient.java) | `send` with a type, `read`, `ANSWER_READER` |
| 5 | [ContactRedactor.java](../../ai-service/src/main/java/dev/jobbot/ai/scoring/ContactRedactor.java) and its test | What counts as a contact, and what must survive |
| 6 | [ProfileFile.java](../../ai-service/src/main/java/dev/jobbot/ai/scoring/ProfileFile.java) | Errors that quote nothing |
| 7 | [VacancyScorer.java](../../ai-service/src/main/java/dev/jobbot/ai/scoring/VacancyScorer.java) | `request`, then `checked`: the core of the stage |
| 8 | [ScoringController.java](../../ai-service/src/main/java/dev/jobbot/ai/scoring/ScoringController.java) | Limits, status codes, reasons only |
| 9 | [ScoringLiveTest.java](../../ai-service/src/test/java/dev/jobbot/ai/scoring/ScoringLiveTest.java) | Injection against the real model |

## Worth noticing

- **The schema holds the shape, the code holds the meaning.** The API does not enforce a range, so 101 is possible and is an error.
- **The answer is read strictly.** A missing field, a number in quotes or 80.5 for a whole number is `NO_ANSWER`, not a quiet conversion.
- **Contacts are removed field by field.** In finished JSON a line break is the two characters `\n`, and a phone number after it would pass.
- **A regular expression crashed on a stranger's text.** A very long dotted address overflowed the stack, because Java matches a repeated group by recursion. The repetition is now bounded.
- **The injection defence is layered and incomplete.** A model that is fooled may also fail to report it. A person still decides whether to apply.
- **A short vacancy scores low.** In the manual check a suitable junior vacancy with a one-line description got 55, under the threshold of 70. This is a case for the eval of stage 4.
- **`Host` is not checked** on the temporary endpoint, so DNS rebinding is not covered.
- **The default profile path assumes `spring-boot:run`.** A jar started from the root needs `JOBBOT_PROFILE`.

## Acceptance criteria

| AC | Checked by | Result |
|---|---|---|
| 1 | `theRequestCarriesTheSchemaOfTheRecord`, `theAnswerComesBackAsTheRecordWithItsPrice` | passed |
| 2 | `fitFollowsTheScore` | passed |
| 3 | `fitFollowsTheScore` (0, 100), `aScoreOutsideTheRangeIsAnError` | passed |
| 4 | `anAnswerThatDoesNotMatchTheRecordIsNoAnswerAndKeepsItsCost`, `aCutOffTypedAnswerIsTruncated`, `aRefusedTypedCallIsRefused` | passed |
| 5 | `theVacancyIsOneJsonObjectInTheUserMessageAndNowhereElse` | passed |
| 6 | `instructionsInTheVacancyLimitTheScoreAndRaiseARedFlag` | passed |
| 7 | `ScoringLiveTest` against the real API, English and Ukrainian | passed, 27 December 2026 |
| 8 | `ContactRedactorTest`, `noEmailOrPhoneReachesTheRequest` | passed |
| 9 | `anUnknownKeyIsNamedAndItsValueIsNot`; the fields of `Profile` | passed |
| 10 | `returnsTheScoreTheUsageAndTheCost`, `aBlankOrTooLongFieldIsRejectedWithoutACall`, `theLongestAllowedFieldsAreAccepted` | passed |
| 11 | `aFailedCallNamesItsReasonAndQuotesNothing`, `aMissingProfileIsUnavailable`, `aScoreOutOfRangeIsABadGateway` | passed |
| 12 | `startsWithoutAProfileAndSaysSo`, `startsWithoutADatabaseAndReportsUp` | passed |
| 13 | `listensOnLocalhostOnly`; `netstat` on the running jar shows 127.0.0.1 | passed |
| 14 | The log assertions of AC 4 and 11, `aBodyThatIsNotJsonIsRejectedAndNotLogged`; the log of the manual check | passed |
| 15 | `scripts/check.sh` without a key: green, the three live tests skipped | passed |

## Manual check

Run on 27 December 2026 against the real API, with `profile.example.yaml` as the profile.

| Step | Result |
|---|---|
| 1. Your own `profile.yaml` | not run |
| 2. A suitable and an unsuitable vacancy | 82 and 3, with reasons in Ukrainian |
| 3. Asking for 100, and two more ways | The live test, a note "for the screening system" (3) and a fake profile tag (4): all reported and flagged |
| 4. A fictional phone and email | The answer does not repeat them |
| 5. Cost against the Claude Console | not compared |

The understanding questions are in [spec.md](spec.md).
