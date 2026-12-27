package dev.jobbot.ai.scoring;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jobbot.scoring")
record ScoringProperties(String model, long maxTokens, int minimumScore) {

    ScoringProperties {
        if (model == null || maxTokens <= 0 || minimumScore < 1 || minimumScore > 100) {
            throw new IllegalArgumentException(
                    "jobbot.scoring needs a model, a positive max-tokens and a minimum-score from 1 to 100");
        }
    }
}
