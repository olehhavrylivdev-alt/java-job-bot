package dev.jobbot.ai.scoring;

import java.util.Optional;

import dev.jobbot.ai.claude.ClaudeUsage;

/** Scoring failed for a reason of its own. Failures of the call itself stay {@code ClaudeException}. */
class ScoringException extends RuntimeException {

    enum Reason {
        NO_PROFILE,
        SCORE_OUT_OF_RANGE
    }

    private final Reason reason;
    private final ClaudeUsage usage;

    /** {@code usage} is null when no call was made. */
    ScoringException(Reason reason, String message, ClaudeUsage usage) {
        super(message);
        this.reason = reason;
        this.usage = usage;
    }

    Reason reason() {
        return reason;
    }

    /** What the call used. Such a call is paid for, although its answer is not accepted. */
    Optional<ClaudeUsage> usage() {
        return Optional.ofNullable(usage);
    }
}
