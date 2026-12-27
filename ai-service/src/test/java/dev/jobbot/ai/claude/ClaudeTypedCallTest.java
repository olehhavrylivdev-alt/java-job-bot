package dev.jobbot.ai.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import dev.jobbot.ai.claude.ClaudeProperties.ModelPrice;

@ExtendWith(OutputCaptureExtension.class)
class ClaudeTypedCallTest {

    record Rating(int score, List<String> reasons) {
    }

    private static final ClaudeRequest REQUEST = new ClaudeRequest(
            "claude-haiku-5-5", "Rate the text.", "Some text.", 256);

    private final JsonMapper json = JsonMapper.builder().build();

    private FakeClaudeApi api;
    private AnthropicClaudeClient client;

    @BeforeEach
    void startTheFakeApi() throws IOException {
        api = new FakeClaudeApi();
        client = new AnthropicClaudeClient(new ClaudeProperties("test-key", api.url(), Duration.ofSeconds(5), 0,
                Map.of("claude-haiku-5-5", new ModelPrice(new BigDecimal("0.10"), new BigDecimal("0.50"), null))));
    }

    @AfterEach
    void stopTheFakeApi() {
        api.close();
    }

    @Test
    void theRequestCarriesTheSchemaOfTheRecord() {
        willAnswerWithText("end_turn", "{\"score\": 80, \"reasons\": []}");

        client.send(REQUEST, Rating.class);

        JsonNode format = json.readTree(api.requests().getFirst().body()).path("output_config").path("format");
        assertThat(format.path("type").asString()).isEqualTo("json_schema");
        assertThat(format.path("schema").path("properties").path("score").path("type").asString())
                .isEqualTo("integer");
        assertThat(format.path("schema").path("properties").path("reasons").path("type").asString())
                .isEqualTo("array");
    }

    @Test
    void theAnswerComesBackAsTheRecordWithItsPrice() {
        willAnswerWithText("end_turn", "{\"score\": 80, \"reasons\": [\"Java\"]}");

        ClaudeTypedResponse<Rating> response = client.send(REQUEST, Rating.class);

        assertThat(response.answer()).isEqualTo(new Rating(80, List.of("Java")));
        assertThat(response.model()).isEqualTo("claude-haiku-5-5");
        assertThat(response.usage().costUsd()).isEqualByComparingTo("0.00035");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "secret-answer",
            "null",
            "{\"reasons\": [\"secret-answer\"]}",
            "{\"score\": null, \"reasons\": [\"secret-answer\"]}",
            "{\"score\": \"80\", \"reasons\": [\"secret-answer\"]}",
            "{\"score\": 80.5, \"reasons\": [\"secret-answer\"]}",
            "{\"score\": 80, \"reasons\": null}",
            "{\"score\": 80, \"reasons\": [], \"secret-answer\": 1}",
            "{\"score\": 80, \"reasons\": []} secret-answer"
    })
    void anAnswerThatDoesNotMatchTheRecordIsNoAnswerAndKeepsItsCost(String text, CapturedOutput output) {
        willAnswerWithText("end_turn", text);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST, Rating.class));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.NO_ANSWER);
        assertThat(error.usage()).isPresent();
        assertThat(stackTraceOf(error)).doesNotContain("secret-answer");
        assertThat(output).doesNotContain("secret-answer");
    }

    @Test
    void aCutOffTypedAnswerIsTruncated() {
        willAnswerWithText("max_tokens", "{\"score\": 8");

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST, Rating.class));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.TRUNCATED);
        assertThat(error.usage()).isPresent();
    }

    @Test
    void aRefusedTypedCallIsRefused() {
        willAnswerWithText("refusal", "No.");

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> client.send(REQUEST, Rating.class));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.REFUSED);
    }

    private static String stackTraceOf(Throwable error) {
        var text = new StringWriter();
        error.printStackTrace(new PrintWriter(text));
        return text.toString();
    }

    private void willAnswerWithText(String stopReason, String text) {
        api.willAnswer("""
                {"id": "msg_01", "type": "message", "role": "assistant", "model": "claude-haiku-5-5",
                 "content": [{"type": "text", "text": %s}], "stop_reason": "%s", "stop_sequence": null,
                 "usage": {"input_tokens": 1000, "output_tokens": 500}}
                """.formatted(json.writeValueAsString(text), stopReason));
    }
}
