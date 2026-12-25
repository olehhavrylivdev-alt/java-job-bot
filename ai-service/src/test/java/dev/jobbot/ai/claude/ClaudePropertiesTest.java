package dev.jobbot.ai.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.io.ClassPathResource;

import dev.jobbot.ai.claude.ClaudeProperties.LongPrompt;
import dev.jobbot.ai.claude.ClaudeProperties.ModelPrice;

class ClaudePropertiesTest {

    @Test
    void theShippedConfigurationHoldsTheCheckedPrices() throws IOException {
        ClaudeProperties properties = shippedProperties();

        ModelPrice haiku = properties.models().get("claude-haiku-5-5");
        assertThat(haiku.input()).isEqualByComparingTo("0.10");
        assertThat(haiku.output()).isEqualByComparingTo("0.50");
        assertThat(haiku.longPrompt().aboveTokens()).isEqualTo(100_000);
        assertThat(haiku.longPrompt().input()).isEqualByComparingTo("0.50");
        assertThat(haiku.longPrompt().output()).isEqualByComparingTo("2.50");

        ModelPrice sonnet = properties.models().get("claude-sonnet-5-6");
        assertThat(sonnet.input()).isEqualByComparingTo("2.00");
        assertThat(sonnet.output()).isEqualByComparingTo("10.00");
        assertThat(sonnet.longPrompt()).isNull();
    }

    @Test
    void theShippedConfigurationLimitsTheCall() throws IOException {
        ClaudeProperties properties = shippedProperties();

        assertThat(properties.baseUrl()).isEqualTo("https://api.anthropic.com");
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(60));
        assertThat(properties.maxRetries()).isEqualTo(2);
    }

    @Test
    void aPriceWithoutAnOutputRateIsRejected() {
        assertThatThrownBy(() -> new ModelPrice(BigDecimal.ONE, null, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("output");
    }

    // A missing or misspelled `above-tokens` binds as 0, which would put every prompt on the higher price.
    @Test
    void aLongPromptPriceWithoutItsLimitIsRejected() {
        assertThatThrownBy(() -> new LongPrompt(0, BigDecimal.ONE, BigDecimal.ONE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("above-tokens");
    }

    // The service must still start: every call then fails with NOT_CONFIGURED.
    @Test
    void noConfiguredPricesMeansNoModels() {
        var properties = new ClaudeProperties("", "http://localhost", Duration.ofSeconds(1), 0, null);

        assertThat(properties.models()).isEmpty();
    }

    @Test
    void theApiKeyIsNotPrinted() {
        var properties = new ClaudeProperties(
                "not-a-real-key", "http://localhost", Duration.ofSeconds(1), 0, Map.of());

        assertThat(properties.toString()).doesNotContain("not-a-real-key");
    }

    // Only the file is read, so a key in the developer's environment stays out of the test.
    private static ClaudeProperties shippedProperties() throws IOException {
        var sources = new MutablePropertySources();
        List.copyOf(new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yaml")))
                .forEach(sources::addLast);
        var binder = new Binder(ConfigurationPropertySources.from(sources),
                new PropertySourcesPlaceholdersResolver(sources));
        return binder.bind("jobbot.claude", ClaudeProperties.class).get();
    }
}
