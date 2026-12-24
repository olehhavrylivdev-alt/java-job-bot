package dev.jobbot.ai.claude;

import java.util.Optional;

public class ClaudeException extends RuntimeException {

    public enum Reason {
        NOT_CONFIGURED,
        TRUNCATED,
        REFUSED,
        NO_ANSWER,
        RATE_LIMITED,
        UNAVAILABLE,
        REJECTED
    }

    private final Reason reason;
    private final ClaudeUsage usage;

    /** {@code usage} is null when the API sent no response, {@code cause} when nothing else failed. */
    public ClaudeException(Reason reason, String message, ClaudeUsage usage, Throwable cause) {
        super(message, cause);
        this.reason = reason;
        this.usage = usage;
    }

    public Reason reason() {
        return reason;
    }

    /** What the call used, present when the API answered. Such a call is usually paid for. */
    public Optional<ClaudeUsage> usage() {
        return Optional.ofNullable(usage);
    }
}
