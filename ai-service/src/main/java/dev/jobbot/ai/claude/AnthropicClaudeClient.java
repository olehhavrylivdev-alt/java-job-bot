package dev.jobbot.ai.claude;

import java.time.Duration;
import java.util.Objects;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.LogLevel;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicInvalidDataException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputTokensDetails;
import com.anthropic.models.messages.RefusalStopDetails;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

class AnthropicClaudeClient implements ClaudeClient {

    private static final Logger log = LoggerFactory.getLogger(AnthropicClaudeClient.class);

    // Strict: a missing, extra or converted value would look like something the model said.
    private static final JsonMapper ANSWER_READER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                    DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES,
                    DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES,
                    DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build();

    private record Answer(String text, String model, ClaudeUsage usage) {
    }

    private final AnthropicClient client;
    private final CostCalculator costCalculator;
    private final boolean hasApiKey;

    AnthropicClaudeClient(ClaudeProperties properties) {
        // A key read from a file often ends with a line break.
        String apiKey = Objects.requireNonNullElse(properties.apiKey(), "").strip();
        // Visible ASCII only. A header cannot hold other characters, and the SDK would throw an error of its own.
        hasApiKey = apiKey.matches("[\\x21-\\x7E]+");
        // Not a startup failure: the build and the health check need no secret.
        if (!hasApiKey) {
            log.warn("ANTHROPIC_API_KEY is not set or is not a valid key: every call to Claude will fail"
                    + " with NOT_CONFIGURED");
        }
        // Not fromEnv(): it can pick up a sign-in stored on the machine and bill another organization.
        client = AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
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
        Answer answer = call(request, params(request).build());
        return new ClaudeResponse(answer.text(), answer.model(), answer.usage());
    }

    @Override
    public <T> ClaudeTypedResponse<T> send(ClaudeRequest request, Class<T> answerType) {
        // The SDK derives the schema. Reading the answer stays here, after the same stop reason checks.
        Answer answer = call(request, params(request).outputConfig(answerType).build().rawParams());
        return new ClaudeTypedResponse<>(read(answer, answerType), answer.model(), answer.usage());
    }

    private static MessageCreateParams.Builder params(ClaudeRequest request) {
        return MessageCreateParams.builder()
                .model(request.model())
                .maxTokens(request.maxTokens())
                .system(request.system())
                .addUserMessage(request.userMessage());
    }

    // No cause on these errors: a parsing error quotes the answer it could not read.
    private static <T> T read(Answer answer, Class<T> answerType) {
        T value = null;
        try {
            value = ANSWER_READER.readValue(answer.text(), answerType);
        } catch (JacksonException e) {
            // Reported below together with the answer "null".
        }
        if (value == null) {
            log.warn("Claude's answer does not match its schema: model={} type={}",
                    answer.model(), answerType.getSimpleName());
            throw new ClaudeException(ClaudeException.Reason.NO_ANSWER,
                    "Claude's answer does not match " + answerType.getSimpleName(), answer.usage(), null);
        }
        return value;
    }

    private Answer call(ClaudeRequest request, MessageCreateParams params) {
        requireConfigured(request.model());
        long started = System.nanoTime();
        // Callers must not depend on SDK classes, so its errors stop here. It has already done the retries.
        try {
            return ask(request.model(), params, started);
        } catch (AnthropicInvalidDataException e) {
            // The API did answer, so the call may be paid for. The body and the SDK's message stay out of the log.
            log.warn("Claude sent an answer that cannot be read: model={} durationMs={}",
                    request.model(), millisSince(started));
            throw new ClaudeException(ClaudeException.Reason.NO_ANSWER, "Claude's answer cannot be read", null, e);
        } catch (AnthropicException e) {
            ClaudeException failure = failed(e);
            // The SDK's message can quote the response, so only the status goes into the log.
            log.warn("Claude call failed: model={} status={} reason={} durationMs={}",
                    request.model(), statusOf(e), failure.reason(), millisSince(started));
            throw failure;
        }
    }

    private Answer ask(String requestedModel, MessageCreateParams params, long started) {
        Message message = client.messages().create(params);
        ClaudeUsage usage = usageOf(requestedModel, message);
        // Before the stop reason is checked: an answer we reject is usually paid for too.
        logAnswer(message, usage, millisSince(started));

        // A list of what is accepted: a stop reason added later must not pass as a full answer.
        StopReason stopReason = message.stopReason().orElse(null);
        if (!StopReason.END_TURN.equals(stopReason)) {
            throw unfinished(message, stopReason, usage);
        }

        // By type: thinking blocks can come before the text, and the text can be split into several blocks.
        String text = message.content().stream()
                .flatMap((ContentBlock block) -> block.text().stream())
                .map(TextBlock::text)
                .collect(Collectors.joining());
        // An empty string would look like a finished, very short answer.
        if (text.isBlank()) {
            throw new ClaudeException(ClaudeException.Reason.NO_ANSWER,
                    "Claude ended its turn without text", usage, null);
        }
        return new Answer(text, message.model().asString(), usage);
    }

    // The usage goes with the error, because such a call is paid for. Some refusals are free and no field
    // says which, so the cost of a refusal is an upper limit.
    private static ClaudeException unfinished(Message message, StopReason stopReason, ClaudeUsage usage) {
        if (StopReason.MAX_TOKENS.equals(stopReason)
                || StopReason.MODEL_CONTEXT_WINDOW_EXCEEDED.equals(stopReason)) {
            return new ClaudeException(ClaudeException.Reason.TRUNCATED,
                    "Claude's answer was cut off: " + stopReason, usage, null);
        }
        if (StopReason.REFUSAL.equals(stopReason)) {
            String category = message.stopDetails()
                    .flatMap(RefusalStopDetails::category)
                    .map(RefusalStopDetails.Category::asString)
                    .orElse("not given");
            return new ClaudeException(ClaudeException.Reason.REFUSED,
                    "Claude refused to answer, category: " + category, usage, null);
        }
        return new ClaudeException(ClaudeException.Reason.NO_ANSWER,
                "Claude stopped without an answer: " + stopReason, usage, null);
    }

    // Ids, counts and durations only. The instructions, the message and the answer never go into a log.
    private static void logAnswer(Message message, ClaudeUsage usage, long durationMs) {
        log.info("Claude answered: id={} model={} stopReason={} inputTokens={} outputTokens={} thinkingTokens={}"
                        + " costUsd={} durationMs={}",
                message.id(), message.model().asString(),
                message.stopReason().map(StopReason::asString).orElse("none"),
                usage.inputTokens(), usage.outputTokens(), usage.thinkingTokens(),
                usage.costUsd().toPlainString(), durationMs);
    }

    private static long millisSince(long startedNanos) {
        return Duration.ofNanos(System.nanoTime() - startedNanos).toMillis();
    }

    // No usage here: the API sent no answer.
    private static ClaudeException failed(AnthropicException error) {
        return switch (error) {
            case AnthropicServiceException http -> new ClaudeException(reasonFor(http.statusCode()),
                    "Claude answered with HTTP " + http.statusCode(), null, http);
            // The network, a timeout, and anything else the SDK gives up on.
            default -> new ClaudeException(ClaudeException.Reason.UNAVAILABLE,
                    "Claude could not be reached", null, error);
        };
    }

    private static String statusOf(AnthropicException error) {
        return error instanceof AnthropicServiceException http ? String.valueOf(http.statusCode()) : "none";
    }

    private static ClaudeException.Reason reasonFor(int status) {
        if (status == 429) {
            return ClaudeException.Reason.RATE_LIMITED;
        }
        // 408 and 409 pass with time, like the server errors.
        if (status == 408 || status == 409 || status >= 500) {
            return ClaudeException.Reason.UNAVAILABLE;
        }
        return ClaudeException.Reason.REJECTED;
    }

    // Checked before the request: an answer whose cost cannot be computed would be paid for and lost.
    private void requireConfigured(String model) {
        if (!hasApiKey) {
            throw new ClaudeException(ClaudeException.Reason.NOT_CONFIGURED,
                    "No usable Claude API key: set ANTHROPIC_API_KEY", null, null);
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
