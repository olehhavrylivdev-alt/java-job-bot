package dev.jobbot.ai.claude;

/** Asks Claude one question and returns a complete answer. Anything else is a {@link ClaudeException}. */
public interface ClaudeClient {

    ClaudeResponse send(ClaudeRequest request);

    /** The answer comes back as {@code answerType}, a record whose schema goes with the request. */
    <T> ClaudeTypedResponse<T> send(ClaudeRequest request, Class<T> answerType);
}
