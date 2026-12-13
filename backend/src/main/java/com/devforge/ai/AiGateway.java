package com.devforge.ai;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.devforge.ai.provider.AIProvider;
import com.devforge.ai.provider.AiCompletion;
import com.devforge.ai.provider.AiCompletionRequest;
import com.devforge.ai.provider.AiProviderException;
import com.devforge.ai.provider.ChatMessage;
import com.devforge.ai.schema.JsonSchemaGenerator;
import com.devforge.ai.usage.AiUsage.Outcome;
import com.devforge.ai.usage.UsageService;
import com.devforge.ai.usage.UsageService.CallContext;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The only way business code talks to an AI model.
 *
 * <ol>
 * <li>Fails fast when no provider is configured or the user's daily budget is spent.</li>
 * <li>Calls the provider with bounded, jittered retries for transient failures.</li>
 * <li>Records tokens and estimated cost for every call, successful or not.</li>
 * <li>Parses the output into the requested record type, runs bean validation and the caller's
 * domain rules, and makes one repair attempt that feeds the problems back to the model.</li>
 * </ol>
 *
 * Output that still fails is rejected with {@code AI_INVALID_OUTPUT}; it is never returned or
 * persisted. Prompts and completions are never logged.
 */
@Service
public class AiGateway {

    private static final Logger log = LoggerFactory.getLogger(AiGateway.class);
    private static final int MAX_REPAIRS = 1;
    private static final int MAX_PROBLEMS_FED_BACK = 12;

    private final AIProvider provider;
    private final UsageService usage;
    private final Validator validator;
    private final AiProperties.Retry retry;
    private final JsonMapper outputMapper;

    public AiGateway(List<AIProvider> providers, AiProperties properties, UsageService usage, Validator validator,
            JsonMapper jsonMapper) {
        this.provider = providers.stream()
                .filter(p -> p.id().equals(properties.provider()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Unknown AI provider: " + properties.provider()));
        this.usage = usage;
        this.validator = validator;
        this.retry = properties.retry();
        this.outputMapper = jsonMapper.rebuild()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .build();
    }

    public boolean isConfigured() {
        return provider.isConfigured();
    }

    public record Result<T>(T value, String model, int attempts) {
    }

    public <T> Result<T> generate(StructuredCall<T> call) {
        if (!provider.isConfigured()) {
            throw AiException.notConfigured();
        }
        if (usage.budgetExceeded(call.userId())) {
            throw AiException.budgetExceeded();
        }
        CallContext context = new CallContext(call.userId(), call.operation(), provider.id(), call.promptId(),
                call.promptVersion(), call.referenceId());
        String model = provider.modelFor(call.tier());
        List<ChatMessage> messages = new ArrayList<>(call.messages());
        String schemaName = call.outputType().getSimpleName();

        for (int attempt = 1; attempt <= 1 + MAX_REPAIRS; attempt++) {
            AiCompletionRequest request = new AiCompletionRequest(call.tier(), List.copyOf(messages), schemaName,
                    JsonSchemaGenerator.schemaFor(call.outputType()), call.maxOutputTokens());
            long started = System.nanoTime();
            AiCompletion completion = completeWithRetry(request, context, model);
            long latencyMs = Duration.ofNanos(System.nanoTime() - started).toMillis();

            switch (completion.finishReason()) {
                case REFUSAL -> {
                    usage.record(context, completion.model(), completion, latencyMs, Outcome.REFUSED);
                    throw AiException.refused();
                }
                case LENGTH -> {
                    // Truncated JSON cannot be repaired by asking again with the same budget.
                    usage.record(context, completion.model(), completion, latencyMs, Outcome.TRUNCATED);
                    log.warn("AI output truncated: operation={} prompt={}@{} model={} outputTokens={}",
                            call.operation(), call.promptId(), call.promptVersion(), completion.model(),
                            completion.outputTokens());
                    throw AiException.invalidOutput();
                }
                default -> {
                    // STOP / OTHER: validate below.
                }
            }

            List<String> problems = new ArrayList<>();
            T value = parse(completion.content(), call.outputType(), problems);
            if (value != null) {
                problems.addAll(beanProblems(value));
                if (problems.isEmpty()) {
                    problems.addAll(call.validator().problems(value));
                }
            }
            if (problems.isEmpty()) {
                usage.record(context, completion.model(), completion, latencyMs, Outcome.SUCCESS);
                log.info("AI call succeeded: operation={} prompt={}@{} model={} attempt={} in={} out={} ms={}",
                        call.operation(), call.promptId(), call.promptVersion(), completion.model(), attempt,
                        completion.inputTokens(), completion.outputTokens(), latencyMs);
                return new Result<>(value, completion.model(), attempt);
            }

            usage.record(context, completion.model(), completion, latencyMs, Outcome.INVALID_OUTPUT);
            log.warn("AI output failed validation: operation={} prompt={}@{} attempt={} problems={}",
                    call.operation(), call.promptId(), call.promptVersion(), attempt, problems.size());
            messages.add(ChatMessage.assistant(completion.content() == null ? "" : completion.content()));
            messages.add(ChatMessage.user(repairInstruction(problems)));
        }
        throw AiException.invalidOutput();
    }

    /** Free-text answer; {@code truncated} is true when the model hit the output limit. */
    public record TextResult(String text, String model, boolean truncated) {
    }

    /**
     * Free-text completion with the same budget check, retries and usage accounting as
     * {@link #generate}. There is no schema to validate against: an empty answer counts as invalid
     * output, and a truncated answer is returned with {@code truncated = true}.
     */
    public TextResult chat(TextCall call) {
        if (!provider.isConfigured()) {
            throw AiException.notConfigured();
        }
        if (usage.budgetExceeded(call.userId())) {
            throw AiException.budgetExceeded();
        }
        CallContext context = new CallContext(call.userId(), call.operation(), provider.id(), call.promptId(),
                call.promptVersion(), call.referenceId());
        String model = provider.modelFor(call.tier());
        AiCompletionRequest request = new AiCompletionRequest(call.tier(), List.copyOf(call.messages()), null, null,
                call.maxOutputTokens());
        long started = System.nanoTime();
        AiCompletion completion = completeWithRetry(request, context, model);
        long latencyMs = Duration.ofNanos(System.nanoTime() - started).toMillis();
        String text = completion.content() == null ? "" : completion.content().strip();

        if (completion.finishReason() == AiCompletion.FinishReason.REFUSAL) {
            usage.record(context, completion.model(), completion, latencyMs, Outcome.REFUSED);
            throw AiException.refused();
        }
        if (text.isEmpty()) {
            usage.record(context, completion.model(), completion, latencyMs, Outcome.INVALID_OUTPUT);
            throw AiException.invalidOutput();
        }
        boolean truncated = completion.finishReason() == AiCompletion.FinishReason.LENGTH;
        usage.record(context, completion.model(), completion, latencyMs,
                truncated ? Outcome.TRUNCATED : Outcome.SUCCESS);
        log.info("AI chat call succeeded: operation={} prompt={}@{} model={} in={} out={} ms={} truncated={}",
                call.operation(), call.promptId(), call.promptVersion(), completion.model(),
                completion.inputTokens(), completion.outputTokens(), latencyMs, truncated);
        return new TextResult(text, completion.model(), truncated);
    }

    private AiCompletion completeWithRetry(AiCompletionRequest request, CallContext context, String model) {
        Duration backoff = retry.initialBackoff();
        for (int attempt = 0; ; attempt++) {
            try {
                return provider.complete(request);
            } catch (AiProviderException e) {
                if (!e.isTransient() || attempt >= retry.maxRetries()) {
                    log.warn("AI provider call failed: operation={} model={} transient={} reason={}",
                            context.operation(), model, e.isTransient(), e.getMessage());
                    usage.record(context, model, new AiCompletion(null, model, 0, 0,
                            AiCompletion.FinishReason.OTHER, null), 0, Outcome.PROVIDER_ERROR);
                    throw AiException.unavailable();
                }
                Duration wait = e.retryAfter() != null ? e.retryAfter() : withJitter(backoff);
                wait = wait.compareTo(retry.maxBackoff()) > 0 ? retry.maxBackoff() : wait;
                log.info("Retrying AI call after transient failure: operation={} attempt={} waitMs={}",
                        context.operation(), attempt + 1, wait.toMillis());
                sleep(wait);
                backoff = backoff.multipliedBy(2);
            }
        }
    }

    private <T> T parse(String content, Class<T> type, List<String> problems) {
        if (content == null || content.isBlank()) {
            problems.add("The response was empty. Return a JSON object that matches the schema.");
            return null;
        }
        try {
            return outputMapper.readValue(content, type);
        } catch (JacksonException e) {
            problems.add("The response was not valid JSON for the schema: " + e.getOriginalMessage());
            return null;
        }
    }

    private <T> List<String> beanProblems(T value) {
        return validator.validate(value).stream()
                .sorted(Comparator.comparing((ConstraintViolation<T> v) -> v.getPropertyPath().toString()))
                .map(v -> "Field '" + v.getPropertyPath() + "' " + v.getMessage() + ".")
                .toList();
    }

    private static String repairInstruction(List<String> problems) {
        StringBuilder text = new StringBuilder(
                "Your previous answer did not pass validation. Fix every problem below and return the complete, "
                        + "corrected JSON object (not a diff):\n");
        problems.stream().limit(MAX_PROBLEMS_FED_BACK).forEach(p -> text.append("- ").append(p).append('\n'));
        return text.toString();
    }

    private static Duration withJitter(Duration base) {
        long millis = Math.max(1, base.toMillis());
        return Duration.ofMillis(millis / 2 + ThreadLocalRandom.current().nextLong(millis / 2 + 1));
    }

    private void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw AiException.unavailable();
        }
    }
}
