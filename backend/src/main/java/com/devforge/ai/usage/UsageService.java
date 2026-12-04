package com.devforge.ai.usage;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.ai.AiProperties;
import com.devforge.ai.provider.AiCompletion;
import com.devforge.ai.usage.AiUsage.Outcome;

/** Records token usage and estimated cost per call and enforces the per-user daily budget. */
@Service
public class UsageService {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    private final AiUsageRepository repository;
    private final AiProperties properties;
    private final Clock clock;

    public UsageService(AiUsageRepository repository, AiProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    public record CallContext(UUID userId, String operation, String provider, String promptId, int promptVersion,
            UUID referenceId) {
    }

    /** Persisted independently of the caller's transaction so failed jobs still account for cost. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(CallContext context, String model, AiCompletion completion, long latencyMs, Outcome outcome) {
        repository.save(new AiUsage(context.userId(), context.operation(), context.provider(), model,
                context.promptId(), context.promptVersion(), completion.inputTokens(), completion.outputTokens(),
                estimateCost(model, completion.inputTokens(), completion.outputTokens()), latencyMs, outcome,
                context.referenceId(), clock.instant()));
    }

    @Transactional(readOnly = true)
    public long tokensUsedToday(UUID userId) {
        return repository.sumTokensSince(userId,
                LocalDate.now(clock.withZone(ZoneOffset.UTC)).atStartOfDay().toInstant(ZoneOffset.UTC));
    }

    /** True when the configured daily budget is exhausted (a budget of 0 disables the check). */
    public boolean budgetExceeded(UUID userId) {
        long budget = properties.limits().dailyTokenBudget();
        return budget > 0 && tokensUsedToday(userId) >= budget;
    }

    /**
     * Estimated USD cost. Providers report dated snapshots (e.g. {@code gpt-5-mini-2025-08-07}),
     * so an exact price entry wins, otherwise the longest configured prefix.
     */
    BigDecimal estimateCost(String model, int inputTokens, int outputTokens) {
        AiProperties.Price price = properties.prices().get(model);
        if (price == null) {
            price = properties.prices().entrySet().stream()
                    .filter(e -> model.startsWith(e.getKey()))
                    .max(Map.Entry.comparingByKey(Comparator.comparingInt(String::length)))
                    .map(Map.Entry::getValue)
                    .orElse(null);
        }
        if (price == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal cost = price.inputPerMillion().multiply(BigDecimal.valueOf(inputTokens))
                .add(price.outputPerMillion().multiply(BigDecimal.valueOf(outputTokens)));
        return cost.divide(MILLION, MathContext.DECIMAL64).setScale(6, RoundingMode.HALF_UP);
    }
}
