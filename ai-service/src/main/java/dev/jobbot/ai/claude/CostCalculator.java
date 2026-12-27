package dev.jobbot.ai.claude;

import java.math.BigDecimal;
import java.util.Map;

import dev.jobbot.ai.claude.ClaudeProperties.LongPrompt;
import dev.jobbot.ai.claude.ClaudeProperties.ModelPrice;

class CostCalculator {

    // Prices are per 10^6 tokens. Moving the decimal point is exact, so nothing is rounded.
    private static final int PER_MILLION = 6;

    private final Map<String, ModelPrice> prices;

    CostCalculator(Map<String, ModelPrice> prices) {
        this.prices = Map.copyOf(prices);
    }

    boolean hasPriceFor(String model) {
        return prices.containsKey(model);
    }

    BigDecimal costUsd(String model, long inputTokens, long outputTokens) {
        ModelPrice price = prices.get(model);
        if (price == null) {
            throw new IllegalArgumentException("No price is configured for the model " + model);
        }
        LongPrompt longPrompt = price.longPrompt();
        if (longPrompt != null && inputTokens > longPrompt.aboveTokens()) {
            return total(longPrompt.input(), inputTokens, longPrompt.output(), outputTokens);
        }
        return total(price.input(), inputTokens, price.output(), outputTokens);
    }

    private static BigDecimal total(BigDecimal inputPrice, long inputTokens,
            BigDecimal outputPrice, long outputTokens) {
        return inputPrice.multiply(BigDecimal.valueOf(inputTokens))
                .add(outputPrice.multiply(BigDecimal.valueOf(outputTokens)))
                .movePointLeft(PER_MILLION);
    }
}
