package dev.jobbot.ai.claude;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.LogLevel;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputTokensDetails;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;

class AnthropicClaudeClient implements ClaudeClient {

    private static final Logger log = LoggerFactory.getLogger(AnthropicClaudeClient.class);

    private final AnthropicClient client;
    private final CostCalculator costCalculator;
    private final boolean hasApiKey;

    AnthropicClaudeClient(ClaudeProperties properties) {
        // Not a startup failure: the build and the health check need no secret.
        hasApiKey = properties.apiKey() != null && !properties.apiKey().isBlank();
        if (!hasApiKey) {
            log.warn("ANTHROPIC_API_KEY is not set: every call to Claude will fail with NOT_CONFIGURED");
        }
        // Not fromEnv(): it can pick up a sign-in stored on the machine and bill another organization.
        client = AnthropicOkHttpClient.builder()
                .apiKey(properties.apiKey())
                .baseUrl(properties.baseUrl())
                .timeout(properties.timeout())
                .maxRetries(properties.maxRetries())
                // The SDK reads ANTHROPIC_LOG on its own. Its debug level prints requests, vacancy text included.
                .logLevel(LogLevel.OFF)
                .build();
        costCalculator = new CostCalculator(properties.models());
    }

    @Override
    public ClaudeResponse send(ClaudeRequest request) {
        requireConfigured(request.model());
        Message message = client.messages().create(MessageCreateParams.builder()
                .model(request.model())
                .maxTokens(request.maxTokens())
                .system(request.system())
                .addUserMessage(request.userMessage())
                .build());
        ClaudeUsage usage = usageOf(request.model(), message);

        // A list of what is accepted: a stop reason added later must not pass as a full answer.
        StopReason stopReason = message.stopReason().orElse(null);
        if (!StopReason.END_TURN.equals(stopReason)) {
            throw new ClaudeException(ClaudeException.Reason.NO_ANSWER,
                    "Claude stopped without an answer: " + stopReason, usage, null);
        }

        // By type: thinking blocks can come before the text, and the text can be split into several blocks.
        String text = message.content().stream()
                .flatMap((ContentBlock block) -> block.text().stream())
                .map(TextBlock::text)
                .collect(Collectors.joining());
        return new ClaudeResponse(text, message.model().asString(), usage);
    }

    // Checked before the request: an answer whose cost cannot be computed would be paid for and lost.
    private void requireConfigured(String model) {
        if (!hasApiKey) {
            throw new ClaudeException(ClaudeException.Reason.NOT_CONFIGURED,
                    "No Claude API key: set ANTHROPIC_API_KEY", null, null);
        }
        if (!costCalculator.hasPriceFor(model)) {
            throw new ClaudeException(ClaudeException.Reason.NOT_CONFIGURED,
                    "No price is configured for the model " + model, null, null);
        }
    }

    // Priced by the model we asked for, because that is the name the prices are configured under.
    private ClaudeUsage usageOf(String requestedModel, Message message) {
        long inputTokens = message.usage().inputTokens();
        long outputTokens = message.usage().outputTokens();
        long thinkingTokens = message.usage().outputTokensDetails()
                .map(OutputTokensDetails::thinkingTokens)
                .orElse(0L);
        return new ClaudeUsage(inputTokens, outputTokens, thinkingTokens,
                costCalculator.costUsd(requestedModel, inputTokens, outputTokens));
    }
}
