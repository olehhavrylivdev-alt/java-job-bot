package dev.jobbot.ai.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import dev.jobbot.ai.claude.ClaudeException;

@ExtendWith(OutputCaptureExtension.class)
class ScoringControllerTest {

    private static final Profile PROFILE = new Profile("secret-profile", 1, List.of("Java"), List.of(), null,
            List.of(), List.of());

    private final FakeClaude claude = new FakeClaude();

    @Test
    void aSuccessfulScoreLogsNothingPrivate(CapturedOutput output) {
        claude.willAnswer(new ScoreAnswer(80, List.of("secret-reason"), List.of(), false));

        post(PROFILE, vacancy("secret-title", "secret-description")).expectStatus().isOk();

        assertThat(output).doesNotContain("secret-");
    }

    @Test
    void returnsTheScoreTheUsageAndTheCost() {
        claude.willAnswer(new ScoreAnswer(80, List.of("Java"), List.of(), false));

        post(PROFILE, vacancy("Java developer", "Spring")).expectStatus().isOk().expectBody()
                .jsonPath("$.result.score").isEqualTo(80)
                .jsonPath("$.result.fit").isEqualTo(true)
                .jsonPath("$.result.reasons[0]").isEqualTo("Java")
                .jsonPath("$.model").isEqualTo("claude-haiku-5-5")
                .jsonPath("$.usage.inputTokens").isEqualTo(1000)
                .jsonPath("$.usage.costUsd").isEqualTo(0.00035);
    }

    @ParameterizedTest
    @CsvSource({
            "0, 1, 0, 0",
            "1, 0, 0, 0",
            "301, 1, 0, 0",
            "1, 20001, 0, 0",
            "1, 1, 301, 0",
            "1, 1, 0, 301"
    })
    void aBlankOrTooLongFieldIsRejectedWithoutACall(int title, int description, int company, int location) {
        var body = Map.of("title", "a".repeat(title), "description", "a".repeat(description),
                "company", "a".repeat(company), "location", "a".repeat(location));

        post(PROFILE, body).expectStatus().isBadRequest().expectBody()
                .jsonPath("$.reason").isEqualTo("INVALID_REQUEST");

        assertThat(claude.request).isNull();
    }

    @Test
    void theLongestAllowedFieldsAreAccepted() {
        var body = Map.of("title", "a".repeat(300), "description", "a".repeat(20000),
                "company", "a".repeat(300), "location", "a".repeat(300));

        post(PROFILE, body).expectStatus().isOk();
    }

    @ParameterizedTest
    @CsvSource({
            "NOT_CONFIGURED, 503", "RATE_LIMITED, 503", "UNAVAILABLE, 503",
            "REJECTED, 502", "TRUNCATED, 502", "REFUSED, 502", "NO_ANSWER, 502"
    })
    void aFailedCallNamesItsReasonAndQuotesNothing(ClaudeException.Reason reason, int status,
            CapturedOutput output) {
        claude.willFail(new ClaudeException(reason, "secret-message", null, new IllegalStateException("secret-cause")));

        String body = post(PROFILE, vacancy("secret-title", "secret-description"))
                .expectStatus().isEqualTo(status)
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(body).isEqualTo("{\"reason\":\"" + reason + "\"}");
        assertThat(output).contains(reason.name()).doesNotContain("secret-");
    }

    @Test
    void aMissingProfileIsUnavailable() {
        post(null, vacancy("Java developer", "Spring")).expectStatus().isEqualTo(503).expectBody()
                .jsonPath("$.reason").isEqualTo("NO_PROFILE");
    }

    @Test
    void aScoreOutOfRangeIsABadGateway() {
        claude.willAnswer(new ScoreAnswer(101, List.of(), List.of(), false));

        post(PROFILE, vacancy("Java developer", "Spring")).expectStatus().isEqualTo(502).expectBody()
                .jsonPath("$.reason").isEqualTo("SCORE_OUT_OF_RANGE");
    }

    @Test
    void aBodyThatIsNotJsonIsRejectedAndNotLogged(CapturedOutput output) {
        client(PROFILE).post().uri("/api/scoring/preview").contentType(MediaType.APPLICATION_JSON)
                .body("{\"title\": secret-title}").exchange()
                .expectStatus().isBadRequest();

        assertThat(output).doesNotContain("secret-");
    }

    // A page on another site can post plain text to localhost without asking. JSON it cannot.
    @Test
    void onlyJsonIsAccepted() {
        client(PROFILE).post().uri("/api/scoring/preview").contentType(MediaType.TEXT_PLAIN)
                .body("{}").exchange()
                .expectStatus().isEqualTo(415);

        assertThat(claude.request).isNull();
    }

    private static Map<String, String> vacancy(String title, String description) {
        return Map.of("title", title, "description", description);
    }

    private RestTestClient.ResponseSpec post(Profile profile, Map<String, String> body) {
        return client(profile).post().uri("/api/scoring/preview").contentType(MediaType.APPLICATION_JSON)
                .body(body).exchange();
    }

    private RestTestClient client(Profile profile) {
        var scorer = new VacancyScorer(claude, () -> Optional.ofNullable(profile),
                new ScoringProperties("claude-haiku-5-5", 4096, 70));
        return RestTestClient.bindToController(new ScoringController(scorer)).build();
    }
}
