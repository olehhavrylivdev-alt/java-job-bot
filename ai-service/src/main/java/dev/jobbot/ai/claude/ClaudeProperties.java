package dev.jobbot.ai.claude;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jobbot.claude")
record ClaudeProperties(String apiKey, String baseUrl, Duration timeout, int maxRetries,
        Map<String, ModelPrice> models) {

    ClaudeProperties {
        models = Objects.requireNonNullElse(models, Map.of());
    }

    // A record prints all its fields, and this one holds the key.
    @Override
    public String toString() {
        return "ClaudeProperties[baseUrl=%s, timeout=%s, maxRetries=%d, models=%s]"
                .formatted(baseUrl, timeout, maxRetries, models);
    }

    /** USD per million tokens. {@code longPrompt} is null for a model with one price for any length. */
    record ModelPrice(BigDecimal input, BigDecimal output, LongPrompt longPrompt) {

        // A misspelled price would otherwise fail only after the call has been paid for.
        ModelPrice {
            Objects.requireNonNull(input, "input price");
            Objects.requireNonNull(output, "output price");
        }
    }

    record LongPrompt(long aboveTokens, BigDecimal input, BigDecimal output) {

        LongPrompt {
            if (aboveTokens <= 0) {
                throw new IllegalArgumentException("above-tokens of a long prompt price must be positive");
            }
            Objects.requireNonNull(input, "long prompt input price");
            Objects.requireNonNull(output, "long prompt output price");
        }
    }
}
