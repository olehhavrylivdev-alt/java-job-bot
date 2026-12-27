package dev.jobbot.ai.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Calls the real API, so it costs money and is started by hand: JOBBOT_LIVE_TEST=true and a key in
 * ANTHROPIC_API_KEY. A key alone must not be enough, or every build on a developer's machine would pay.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfEnvironmentVariable(named = "JOBBOT_LIVE_TEST", matches = "true")
class ClaudeLiveTest {

    private static final String MODEL = "claude-haiku-5-5";

    @Autowired
    ClaudeClient client;

    @Test
    void aShortQuestionGetsAnAnswerWithItsPrice() {
        // Thinking counts toward the limit, so it is far above what one word needs.
        var request = new ClaudeRequest(MODEL, "Answer with one word.", "What is the capital of France?", 1024);

        ClaudeResponse response = client.send(request);

        assertThat(response.text()).containsIgnoringCase("Paris");
        assertThat(response.usage().inputTokens()).isPositive();
        assertThat(response.usage().costUsd()).isPositive();
    }

    @Test
    void aLongAnswerWithATinyLimitIsTruncated() {
        var request = new ClaudeRequest(MODEL, "Answer in detail.", "Describe the history of the printing press.", 16);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(request));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.TRUNCATED);
        assertThat(error.usage()).isPresent();
    }
}
