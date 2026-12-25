package dev.jobbot.ai.claude;

/**
 * {@code system} holds our instructions and {@code userMessage} the data to work on. They stay apart, so text
 * written by a stranger is never read as an instruction of ours.
 */
public record ClaudeRequest(String model, String system, String userMessage, long maxTokens) {
}
