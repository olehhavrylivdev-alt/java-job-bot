package dev.jobbot.ai.claude;

public record ClaudeResponse(String text, String model, ClaudeUsage usage) {
}
