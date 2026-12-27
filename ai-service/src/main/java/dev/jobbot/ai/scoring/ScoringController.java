package dev.jobbot.ai.scoring;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import dev.jobbot.ai.claude.ClaudeException;

/**
 * For checking scores by hand until Kafka takes over at stage 7. It spends money and has no login, so the
 * service listens on localhost only.
 */
@RestController
class ScoringController {

    private static final Logger log = LoggerFactory.getLogger(ScoringController.class);

    // Every character is paid for, so a request has limits.
    private static final int MAX_LINE = 300;
    private static final int MAX_DESCRIPTION = 20_000;

    private static final String INVALID_REQUEST = "INVALID_REQUEST";

    private final VacancyScorer scorer;

    ScoringController(VacancyScorer scorer) {
        this.scorer = scorer;
    }

    record Failure(String reason) {
    }

    // JSON only: a page on another site cannot send it here without a permission that nobody gives.
    @PostMapping(path = "/api/scoring/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> preview(@RequestBody Vacancy vacancy) {
        if (isBlank(vacancy.title()) || isBlank(vacancy.description())
                || isLonger(vacancy.title(), MAX_LINE) || isLonger(vacancy.company(), MAX_LINE)
                || isLonger(vacancy.location(), MAX_LINE) || isLonger(vacancy.description(), MAX_DESCRIPTION)) {
            return failure(HttpStatus.BAD_REQUEST, INVALID_REQUEST);
        }
        return ResponseEntity.ok(scorer.score(vacancy));
    }

    // Reasons only, here and below: a message or a cause can quote the vacancy or the answer.
    @ExceptionHandler
    ResponseEntity<Failure> claudeFailed(ClaudeException error) {
        HttpStatus status = switch (error.reason()) {
            case NOT_CONFIGURED, RATE_LIMITED, UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case TRUNCATED, REFUSED, NO_ANSWER, REJECTED -> HttpStatus.BAD_GATEWAY;
        };
        log.warn("Scoring failed: reason={}", error.reason());
        return failure(status, error.reason().name());
    }

    @ExceptionHandler
    ResponseEntity<Failure> scoringFailed(ScoringException error) {
        HttpStatus status = switch (error.reason()) {
            case NO_PROFILE -> HttpStatus.SERVICE_UNAVAILABLE;
            case SCORE_OUT_OF_RANGE -> HttpStatus.BAD_GATEWAY;
        };
        log.warn("Scoring failed: reason={}", error.reason());
        return failure(status, error.reason().name());
    }

    // Spring would log the parser's message, which quotes the body.
    @ExceptionHandler
    ResponseEntity<Failure> unreadable(HttpMessageNotReadableException error) {
        return failure(HttpStatus.BAD_REQUEST, INVALID_REQUEST);
    }

    private static ResponseEntity<Failure> failure(HttpStatus status, String reason) {
        return ResponseEntity.status(status).body(new Failure(reason));
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static boolean isLonger(String text, int limit) {
        return text != null && text.length() > limit;
    }
}
