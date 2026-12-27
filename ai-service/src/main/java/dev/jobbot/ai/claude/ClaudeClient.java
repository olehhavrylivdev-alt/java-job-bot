package dev.jobbot.ai.claude;

/** Asks Claude one question and returns a complete answer. Anything else is a {@link ClaudeException}. */
public interface ClaudeClient {

    ClaudeResponse send(ClaudeRequest request);
}
