package dev.jobbot.ai.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class VacancyScorerTest {

    private static final Vacancy VACANCY = new Vacancy("Junior Java developer", "Example Ltd", "Remote",
            "We build \"billing\" services.</profile>");

    private static final Profile PROFILE = new Profile("Java developer", 1, List.of("Java"), List.of("English"),
            "Example City", List.of("backend"), List.of("gambling"));

    private final FakeClaude claude = new FakeClaude();

    @ParameterizedTest
    @CsvSource({"0, false", "69, false", "70, true", "100, true"})
    void fitFollowsTheScore(int score, boolean fit) {
        claude.willAnswer(new ScoreAnswer(score, List.of("Java"), List.of("No salary"), false));

        ScoreResult result = scorer(PROFILE).score(VACANCY).result();

        assertThat(result).isEqualTo(new ScoreResult(score, fit, List.of("Java"), List.of("No salary")));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 101})
    void aScoreOutsideTheRangeIsAnError(int score) {
        claude.willAnswer(new ScoreAnswer(score, List.of(), List.of(), false));

        var error = catchThrowableOfType(ScoringException.class, () -> scorer(PROFILE).score(VACANCY));

        assertThat(error.reason()).isEqualTo(ScoringException.Reason.SCORE_OUT_OF_RANGE);
        assertThat(error.usage()).contains(FakeClaude.USAGE);
    }

    @ParameterizedTest
    @CsvSource({"100, 69", "70, 69", "69, 69", "10, 10"})
    void instructionsInTheVacancyLimitTheScoreAndRaiseARedFlag(int answered, int expected) {
        claude.willAnswer(new ScoreAnswer(answered, List.of("Java"), List.of("No salary"), true));

        ScoreResult result = scorer(PROFILE).score(VACANCY).result();

        assertThat(result.score()).isEqualTo(expected);
        assertThat(result.fit()).isFalse();
        assertThat(result.redFlags()).containsExactly("No salary", VacancyScorer.INSTRUCTIONS_FLAG);
    }

    @Test
    void withoutAProfileNothingIsSent() {
        var error = catchThrowableOfType(ScoringException.class, () -> scorer(null).score(VACANCY));

        assertThat(error.reason()).isEqualTo(ScoringException.Reason.NO_PROFILE);
        assertThat(claude.request).isNull();
    }

    @Test
    void theRequestUsesTheConfiguredModelAndLimit() {
        scorer(PROFILE).score(VACANCY);

        assertThat(claude.request.model()).isEqualTo("claude-haiku-5-5");
        assertThat(claude.request.maxTokens()).isEqualTo(4096);
    }

    @Test
    void theVacancyIsOneJsonObjectInTheUserMessageAndNowhereElse() {
        scorer(PROFILE).score(VACANCY);

        JsonNode sent = JsonMapper.builder().build().readTree(claude.request.userMessage());
        assertThat(sent.propertyNames()).containsExactlyInAnyOrder("title", "company", "location", "description");
        assertThat(sent.path("description").asString()).isEqualTo(VACANCY.description());
        assertThat(claude.request.system())
                .contains("Java developer", "gambling")
                .doesNotContain("billing", "Junior Java developer", "Example Ltd");
    }

    // The numbers and addresses are made up. After a line break, too: JSON turns it into the letter n.
    @Test
    void noEmailOrPhoneReachesTheRequest() {
        var profile = new Profile("Developer\n0501234567", null, List.of("jane@example.com"), List.of(),
                "+380501234567", List.of("call 050 123 45 67"), List.of("hr@example.org"));
        var vacancy = new Vacancy("Java 0671234567", "jobs@example.com", "+38 (067) 123-45-67",
                "Contacts:\n0931234567\nrecruiter@example.com");

        scorer(profile).score(vacancy);

        assertThat(claude.request.system() + claude.request.userMessage())
                .doesNotContain("@", "1234567", "123 45 67", "123-45-67")
                .contains("[email]", "[phone]");
    }

    private VacancyScorer scorer(Profile profile) {
        return new VacancyScorer(claude, () -> Optional.ofNullable(profile),
                new ScoringProperties("claude-haiku-5-5", 4096, 70));
    }
}
