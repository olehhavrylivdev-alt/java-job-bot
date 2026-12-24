package dev.jobbot.ai.claude;

import java.math.BigDecimal;

/** {@code thinkingTokens} are a part of {@code outputTokens}, not an addition to them. */
public record ClaudeUsage(long inputTokens, long outputTokens, long thinkingTokens, BigDecimal costUsd) {
}
