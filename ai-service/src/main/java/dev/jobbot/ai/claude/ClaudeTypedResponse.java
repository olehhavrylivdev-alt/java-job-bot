package dev.jobbot.ai.claude;

/** An answer that the API held to the schema of {@code T}. The values still need checking. */
public record ClaudeTypedResponse<T>(T answer, String model, ClaudeUsage usage) {
}
