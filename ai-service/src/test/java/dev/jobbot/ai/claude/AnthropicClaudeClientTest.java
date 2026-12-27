package dev.jobbot.ai.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

import org.json.JSONException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;

import dev.jobbot.ai.claude.ClaudeProperties.ModelPrice;

@ExtendWith(OutputCaptureExtension.class)
class AnthropicClaudeClientTest {

    private static final ClaudeRequest REQUEST = new ClaudeRequest(
            "claude-haiku-5-5", "Answer in one word.", "Say hello.", 256);

    private static final String ERROR_BODY = """
            {"type": "error", "error": {"type": "api_error", "message": "Something went wrong."}}
            """;

    private FakeClaudeApi api;
    private AnthropicClaudeClient client;

    @BeforeEach
    void startTheFakeApi() throws IOException {
        api = new FakeClaudeApi();
        client = clientWithKey("test-key");
    }

    @AfterEach
    void stopTheFakeApi() {
        api.close();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void aMissingKeyFailsWithoutSendingAnything(String apiKey) {
        AnthropicClaudeClient keyless = clientWithKey(apiKey);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> keyless.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.NOT_CONFIGURED);
        assertThat(error).hasMessageContaining("ANTHROPIC_API_KEY");
        assertThat(error.usage()).isEmpty();
        assertThat(api.requests()).isEmpty();
    }

    // The answer of an unpriced model would be paid for and then thrown away, as its cost is unknown.
    @Test
    void aModelWithoutAPriceFailsWithoutSendingAnything() {
        var request = new ClaudeRequest("claude-unpriced", "Answer in one word.", "Say hello.", 256);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(request));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.NOT_CONFIGURED);
        assertThat(error).hasMessageContaining("claude-unpriced");
        assertThat(error.usage()).isEmpty();
        assertThat(api.requests()).isEmpty();
    }

    @Test
    void returnsAllTextBlocksJoinedWithTheModelTheTokensAndTheCost() {
        api.willAnswer(message("end_turn", """
                {"type": "thinking", "thinking": "Greet them.", "signature": "c2ln"},
                {"type": "text", "text": "Hello, "},
                {"type": "text", "text": "world"}
                """, """
                {"input_tokens": 1000, "output_tokens": 500, "output_tokens_details": {"thinking_tokens": 200}}
                """));

        ClaudeResponse response = client.send(REQUEST);

        assertThat(response.text()).isEqualTo("Hello, world");
        assertThat(response.model()).isEqualTo("claude-haiku-5-5");
        assertThat(response.usage().inputTokens()).isEqualTo(1000);
        assertThat(response.usage().outputTokens()).isEqualTo(500);
        assertThat(response.usage().thinkingTokens()).isEqualTo(200);
        // 200 thinking tokens are inside the 500 output tokens, so they are not charged twice.
        assertThat(response.usage().costUsd()).isEqualByComparingTo("0.00035");
    }

    @Test
    void anAnswerWithoutAThinkingCountReportsZeroThinkingTokens() {
        api.willAnswer(message("end_turn", """
                {"type": "text", "text": "Hello"}
                """, """
                {"input_tokens": 10, "output_tokens": 2}
                """));

        ClaudeResponse response = client.send(REQUEST);

        assertThat(response.usage().thinkingTokens()).isZero();
    }

    @Test
    void sendsOnlyWhatTheCallerAskedForWithTheConfiguredKey() throws JSONException {
        api.willAnswer(message("end_turn", """
                {"type": "text", "text": "Hello"}
                """, """
                {"input_tokens": 10, "output_tokens": 2}
                """));

        client.send(REQUEST);

        assertThat(api.requests()).hasSize(1);
        var sent = api.requests().getFirst();
        assertThat(sent.method()).isEqualTo("POST");
        assertThat(sent.path()).isEqualTo("/v1/messages");
        assertThat(sent.headers().getFirst("authorization")).isEqualTo("Bearer test-key");
        // Strict: no thinking, effort or cache_control slips into the request.
        JSONAssert.assertEquals("""
                {
                  "model": "claude-haiku-5-5",
                  "max_tokens": 256,
                  "system": "Answer in one word.",
                  "messages": [{"role": "user", "content": "Say hello."}]
                }
                """, sent.body(), JSONCompareMode.STRICT);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "pause_turn", "tool_use", "stop_sequence", "schema_enforcement_failed", "a_reason_added_next_year"})
    void anAnswerThatDidNotEndItsTurnIsNotReturned(String stopReason) {
        api.willAnswer(message(stopReason, """
                {"type": "text", "text": "Hel"}
                """, """
                {"input_tokens": 1000, "output_tokens": 500}
                """));

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.NO_ANSWER);
        assertThat(error).hasMessageContaining(stopReason);
        assertThat(error.usage()).hasValueSatisfying(usage ->
                assertThat(usage.costUsd()).isEqualByComparingTo("0.00035"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"max_tokens", "model_context_window_exceeded"})
    void aCutOffAnswerIsTruncatedAndItsTextIsNotReturned(String stopReason) {
        api.willAnswer(message(stopReason, """
                {"type": "text", "text": "Dear hiring mana"}
                """, """
                {"input_tokens": 1000, "output_tokens": 500}
                """));

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.TRUNCATED);
        assertThat(error.getMessage()).doesNotContain("Dear hiring mana");
        assertThat(error.usage()).hasValueSatisfying(usage ->
                assertThat(usage.costUsd()).isEqualByComparingTo("0.00035"));
    }

    @Test
    void aRefusalNamesItsCategoryAndKeepsItsCost() {
        api.willAnswer(refusal("""
                {"type": "refusal", "category": "cyber", "explanation": "Declined."}
                """));

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.REFUSED);
        assertThat(error).hasMessageContaining("cyber");
        assertThat(error.usage()).hasValueSatisfying(usage -> {
            assertThat(usage.inputTokens()).isEqualTo(1000);
            assertThat(usage.costUsd()).isEqualByComparingTo("0.00035");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "{\"type\": \"refusal\", \"category\": null, \"explanation\": null}"})
    void aRefusalWithoutACategoryIsStillARefusal(String stopDetails) {
        api.willAnswer(refusal(stopDetails));

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.REFUSED);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "{\"type\": \"thinking\", \"thinking\": \"Hm.\", \"signature\": \"c2ln\"}",
            "{\"type\": \"text\", \"text\": \" \"}"})
    void anEndedTurnWithoutTextIsNotAnAnswer(String contentBlocks) {
        api.willAnswer(message("end_turn", contentBlocks, """
                {"input_tokens": 1000, "output_tokens": 500}
                """));

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.NO_ANSWER);
        assertThat(error.usage()).hasValueSatisfying(usage ->
                assertThat(usage.costUsd()).isEqualByComparingTo("0.00035"));
    }

    @ParameterizedTest
    @CsvSource({
            "408, UNAVAILABLE",
            "409, UNAVAILABLE",
            "429, RATE_LIMITED",
            "500, UNAVAILABLE",
            "529, UNAVAILABLE"})
    void aTemporaryFailureIsSentThreeTimesAndThenReported(int status, ClaudeException.Reason reason) {
        api.willAnswer(status, ERROR_BODY);
        AnthropicClaudeClient retrying = client(api.url(), Duration.ofSeconds(5), 2);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> retrying.send(REQUEST));

        assertThat(api.requests()).hasSize(3);
        assertThat(error.reason()).isEqualTo(reason);
        assertThat(error).hasMessageContaining(String.valueOf(status));
        assertThat(error).hasCauseInstanceOf(AnthropicServiceException.class);
        assertThat(error.usage()).isEmpty();
    }

    @Test
    void aRateLimitThatPassesReturnsTheAnswer() {
        api.willAnswer(429, ERROR_BODY);
        api.willAnswer(message("end_turn", """
                {"type": "text", "text": "Hello"}
                """, """
                {"input_tokens": 10, "output_tokens": 2}
                """));
        AnthropicClaudeClient retrying = client(api.url(), Duration.ofSeconds(5), 2);

        ClaudeResponse response = retrying.send(REQUEST);

        assertThat(response.text()).isEqualTo("Hello");
        assertThat(api.requests()).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 404, 413})
    void aRejectedRequestIsSentOnce(int status) {
        api.willAnswer(status, ERROR_BODY);
        AnthropicClaudeClient retrying = client(api.url(), Duration.ofSeconds(5), 2);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> retrying.send(REQUEST));

        assertThat(api.requests()).hasSize(1);
        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.REJECTED);
        assertThat(error).hasCauseInstanceOf(AnthropicServiceException.class);
    }

    @Test
    void aRefusedConnectionIsUnavailable() throws IOException {
        var stopped = new FakeClaudeApi();
        String url = stopped.url();
        stopped.close();
        AnthropicClaudeClient unreachable = client(url, Duration.ofSeconds(5), 0);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> unreachable.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.UNAVAILABLE);
        assertThat(error).hasCauseInstanceOf(AnthropicIoException.class);
    }

    @Test
    void noAnswerWithinTheTimeoutIsUnavailable() {
        AnthropicClaudeClient impatient = client(api.url(), Duration.ofSeconds(1), 0);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> impatient.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.UNAVAILABLE);
        assertThat(api.requests()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"<html>Bad gateway</html>", "{\"id\": \"msg_test_1\", \"type\": \"message\"}"})
    void anAnswerThatCannotBeReadIsNotAnAnswer(String body) {
        api.willAnswer(body);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.NO_ANSWER);
        assertThat(error.usage()).isEmpty();
    }

    @Test
    void anAnswerWritesOneLineWithItsTokensAndCostAndNoneOfItsText(CapturedOutput output) {
        api.willAnswer(message("end_turn", """
                {"type": "text", "text": "the-answer-text"}
                """, """
                {"input_tokens": 1000, "output_tokens": 500, "output_tokens_details": {"thinking_tokens": 200}}
                """).replace("msg_test_1", "msg_logged_success"));

        client.send(REQUEST);

        assertThat(output.getAll().lines().filter(line -> line.contains("msg_logged_success")))
                .singleElement()
                .asString()
                .contains("model=claude-haiku-5-5", "stopReason=end_turn", "inputTokens=1000",
                        "outputTokens=500", "thinkingTokens=200", "costUsd=0.00035")
                .containsPattern("durationMs=\\d+");
        assertThat(output).doesNotContain("Answer in one word.", "Say hello.", "the-answer-text", "test-key");
    }

    @Test
    void anAnswerThatIsNotUsableIsLoggedToo(CapturedOutput output) {
        api.willAnswer(message("max_tokens", """
                {"type": "text", "text": "half-a-letter"}
                """, """
                {"input_tokens": 1000, "output_tokens": 500}
                """).replace("msg_test_1", "msg_logged_truncated"));

        catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST));

        assertThat(output.getAll().lines().filter(line -> line.contains("msg_logged_truncated")))
                .singleElement()
                .asString()
                .contains("stopReason=max_tokens", "costUsd=0.00035");
        assertThat(output).doesNotContain("half-a-letter", "Say hello.");
    }

    @Test
    void anUnreadableAnswerIsLoggedWithoutItsBody(CapturedOutput output) {
        api.willAnswer("<html>the-unreadable-body</html>");

        catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST));

        assertThat(output.getAll().lines().filter(line -> line.contains("cannot be read")))
                .singleElement()
                .asString()
                .contains("model=claude-haiku-5-5")
                .containsPattern("durationMs=\\d+");
        assertThat(output).doesNotContain("the-unreadable-body", "Say hello.");
    }

    @Test
    void aFailedCallWritesOneLineWithItsStatusAndNoneOfTheRequest(CapturedOutput output) {
        api.willAnswer(429, ERROR_BODY);
        AnthropicClaudeClient retrying = client(api.url(), Duration.ofSeconds(5), 2);

        catchThrowableOfType(ClaudeException.class, () -> retrying.send(REQUEST));

        assertThat(output.getAll().lines().filter(line -> line.contains("Claude call failed")))
                .singleElement()
                .asString()
                .contains("model=claude-haiku-5-5", "status=429", "reason=RATE_LIMITED")
                .containsPattern("durationMs=\\d+");
        assertThat(output).doesNotContain("Answer in one word.", "Say hello.", "test-key", "Something went wrong.");
    }

    // A key read from a file often ends with a line break, which an HTTP header cannot hold.
    @ParameterizedTest
    @ValueSource(strings = {"test-key\n", "test-key\r\n", "  test-key  "})
    void spaceAroundTheKeyIsNotSent(String apiKey) {
        api.willAnswer(message("end_turn", """
                {"type": "text", "text": "Hello"}
                """, """
                {"input_tokens": 10, "output_tokens": 2}
                """));

        clientWithKey(apiKey).send(REQUEST);

        assertThat(api.requests().getFirst().headers().getFirst("authorization")).isEqualTo("Bearer test-key");
    }

    // A header cannot hold these. The SDK would throw its own exception, past our error handling.
    @ParameterizedTest
    @ValueSource(strings = {"test\nkey", "test key", "\uFEFFtest-key", "test\u00e9key"})
    void aKeyThatCannotBeSentFailsWithoutSendingAnything(String apiKey) {
        AnthropicClaudeClient misconfigured = clientWithKey(apiKey);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> misconfigured.send(REQUEST));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.NOT_CONFIGURED);
        assertThat(error).hasMessageContaining("ANTHROPIC_API_KEY");
        assertThat(error.getMessage()).doesNotContain(apiKey);
        assertThat(api.requests()).isEmpty();
    }

    private AnthropicClaudeClient clientWithKey(String apiKey) {
        return client(apiKey, api.url(), Duration.ofSeconds(5), 0);
    }

    private static AnthropicClaudeClient client(String url, Duration timeout, int maxRetries) {
        return client("test-key", url, timeout, maxRetries);
    }

    private static AnthropicClaudeClient client(String apiKey, String url, Duration timeout, int maxRetries) {
        var price = new ModelPrice(new BigDecimal("0.10"), new BigDecimal("0.50"), null);
        return new AnthropicClaudeClient(new ClaudeProperties(
                apiKey, url, timeout, maxRetries, Map.of("claude-haiku-5-5", price)));
    }

    private static String refusal(String stopDetails) {
        return message("refusal", "", """
                {"input_tokens": 1000, "output_tokens": 500}
                """).replace("\"stop_sequence\": null", "\"stop_sequence\": null, \"stop_details\": " + stopDetails);
    }

    private static String message(String stopReason, String contentBlocks, String usage) {
        return """
                {
                  "id": "msg_test_1",
                  "type": "message",
                  "role": "assistant",
                  "model": "claude-haiku-5-5",
                  "content": [%s],
                  "stop_reason": "%s",
                  "stop_sequence": null,
                  "usage": %s
                }
                """.formatted(contentBlocks, stopReason, usage);
    }
}
