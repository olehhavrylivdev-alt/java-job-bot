package dev.jobbot.ai.scoring;

import dev.jobbot.ai.claude.ClaudeUsage;

/** A score together with what it cost. */
record Scoring(ScoreResult result, String model, ClaudeUsage usage) {
}
