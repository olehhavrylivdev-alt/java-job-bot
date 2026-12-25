package dev.jobbot.ai.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.jobbot.ai.claude.ClaudeProperties.LongPrompt;
import dev.jobbot.ai.claude.ClaudeProperties.ModelPrice;

class CostCalculatorTest {

    private final CostCalculator calculator = new CostCalculator(Map.of(
            "claude-haiku-5-5", new ModelPrice(new BigDecimal("0.10"), new BigDecimal("0.50"),
                    new LongPrompt(100_000, new BigDecimal("0.50"), new BigDecimal("2.50"))),
            "claude-sonnet-5-6", new ModelPrice(new BigDecimal("2.00"), new BigDecimal("10.00"), null)));

    @Test
    void chargesInputAndOutputTokensAtTheirOwnPrices() {
        BigDecimal cost = calculator.costUsd("claude-haiku-5-5", 1_000, 500);

        assertThat(cost).isEqualByComparingTo("0.00035");
    }

    @ParameterizedTest
    @CsvSource({
            "100000, 0.0105",
            "100001, 0.0525005",
    })
    void usesTheLongPromptPricesOnlyAboveTheLimit(long inputTokens, BigDecimal expected) {
        BigDecimal cost = calculator.costUsd("claude-haiku-5-5", inputTokens, 1_000);

        assertThat(cost).isEqualByComparingTo(expected);
    }

    @Test
    void aModelWithoutALongPromptPriceKeepsItsPriceForAnyLength() {
        BigDecimal cost = calculator.costUsd("claude-sonnet-5-6", 200_000, 1_000);

        assertThat(cost).isEqualByComparingTo("0.41");
    }

    @Test
    void aModelWithoutPricesGetsNoCost() {
        assertThatThrownBy(() -> calculator.costUsd("claude-unknown", 1, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("claude-unknown");
    }
}
