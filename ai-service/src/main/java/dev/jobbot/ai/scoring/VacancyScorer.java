package dev.jobbot.ai.scoring;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

import tools.jackson.databind.json.JsonMapper;

import dev.jobbot.ai.claude.ClaudeClient;
import dev.jobbot.ai.claude.ClaudeRequest;
import dev.jobbot.ai.claude.ClaudeTypedResponse;
import dev.jobbot.ai.claude.ClaudeUsage;
import dev.jobbot.ai.prompt.Prompts;

class VacancyScorer {

    static final String INSTRUCTIONS_FLAG =
            "The vacancy contains instructions for the model, so the score is limited.";

    private final ClaudeClient claude;
    private final Supplier<Optional<Profile>> profile;
    private final ScoringProperties properties;
    private final String instructions = Prompts.load("score-v1");
    private final ContactRedactor redactor = new ContactRedactor();
    private final JsonMapper json = JsonMapper.builder().build();

    VacancyScorer(ClaudeClient claude, Supplier<Optional<Profile>> profile, ScoringProperties properties) {
        this.claude = claude;
        this.profile = profile;
        this.properties = properties;
    }

    Scoring score(Vacancy vacancy) {
        Profile candidate = profile.get().orElseThrow(() -> new ScoringException(ScoringException.Reason.NO_PROFILE,
                "There is no profile to score against", null));
        ClaudeTypedResponse<ScoreAnswer> response = claude.send(request(candidate, vacancy), ScoreAnswer.class);
        return new Scoring(checked(response.answer(), response.usage()), response.model(), response.usage());
    }

    // Instructions and the profile are ours and go into system. The vacancy goes into the user message only.
    private ClaudeRequest request(Profile candidate, Vacancy vacancy) {
        String system = instructions + "\n<profile>\n" + json.writeValueAsString(redacted(candidate))
                + "\n</profile>\n";
        return new ClaudeRequest(properties.model(), system, json.writeValueAsString(redacted(vacancy)),
                properties.maxTokens());
    }

    // Field by field, before the JSON is built: in JSON a line break becomes "\n", and a number that follows
    // it would look like a part of a word.
    private Profile redacted(Profile p) {
        return new Profile(redacted(p.headline()), p.experienceYears(), redacted(p.skills()),
                redacted(p.languages()), redacted(p.location()), redacted(p.lookingFor()),
                redacted(p.dealBreakers()));
    }

    private Vacancy redacted(Vacancy v) {
        return new Vacancy(redacted(v.title()), redacted(v.company()), redacted(v.location()),
                redacted(v.description()));
    }

    private List<String> redacted(List<String> texts) {
        return texts.stream().map(this::redacted).toList();
    }

    private String redacted(String text) {
        return text == null ? null : redactor.redact(text);
    }

    // The schema guarantees a whole number, not its range. Not clamped: such an answer is not to be trusted.
    private ScoreResult checked(ScoreAnswer answer, ClaudeUsage usage) {
        int score = answer.score();
        if (score < 0 || score > 100) {
            throw new ScoringException(ScoringException.Reason.SCORE_OUT_OF_RANGE,
                    "Claude gave a score outside 0 to 100: " + score, usage);
        }
        List<String> redFlags = answer.redFlags();
        // A vacancy that tries to steer the model never fits, whatever score it got.
        if (answer.instructionsInVacancy()) {
            score = Math.min(score, properties.minimumScore() - 1);
            redFlags = Stream.concat(redFlags.stream(), Stream.of(INSTRUCTIONS_FLAG)).toList();
        }
        return new ScoreResult(score, score >= properties.minimumScore(), answer.reasons(), redFlags);
    }
}
