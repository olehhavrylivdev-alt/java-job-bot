package dev.jobbot.ai.scoring;

/** Scoring failed for a reason of its own. Failures of the call itself stay {@code ClaudeException}. */
class ScoringException extends RuntimeException {

    enum Reason {
        NO_PROFILE,
        SCORE_OUT_OF_RANGE
    }

    private final Reason reason;

    ScoringException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    Reason reason() {
        return reason;
    }
}
