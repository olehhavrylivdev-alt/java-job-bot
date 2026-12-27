package dev.jobbot.ai.scoring;

import java.math.BigDecimal;
import java.util.List;

import dev.jobbot.ai.claude.ClaudeClient;
import dev.jobbot.ai.claude.ClaudeException;
import dev.jobbot.ai.claude.ClaudeRequest;
import dev.jobbot.ai.claude.ClaudeResponse;
import dev.jobbot.ai.claude.ClaudeTypedResponse;
import dev.jobbot.ai.claude.ClaudeUsage;

class FakeClaude implements ClaudeClient {

    static final ClaudeUsage USAGE = new ClaudeUsage(1000, 500, 0, new BigDecimal("0.00035"));

    ClaudeRequest request;
    private ScoreAnswer answer = new ScoreAnswer(50, List.of(), List.of(), false);

    private ClaudeException failure;

    void willFail(ClaudeException failure) {
        this.failure = failure;
    }

    void willAnswer(ScoreAnswer answer) {
        this.answer = answer;
    }

    @Override
    public ClaudeResponse send(ClaudeRequest request) {
        throw new UnsupportedOperationException("Scoring asks for a typed answer");
    }

    @Override
    public <T> ClaudeTypedResponse<T> send(ClaudeRequest request, Class<T> answerType) {
        this.request = request;
        if (failure != null) {
            throw failure;
        }
        return new ClaudeTypedResponse<>(answerType.cast(answer), request.model(), USAGE);
    }
}
