package com.devforge.ai;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** {@code devforge.ai.*}: provider selection, credentials (from env only), retries and limits. */
@ConfigurationProperties(prefix = "devforge.ai")
public record AiProperties(
        @DefaultValue("openai") String provider,
        @DefaultValue OpenAi openai,
        @DefaultValue Retry retry,
        @DefaultValue Limits limits,
        @DefaultValue Map<String, Price> prices) {

    public record OpenAi(
            /* Never logged. Empty means "not configured". */
            @DefaultValue("") String apiKey,
            @DefaultValue("https://api.openai.com/v1") String baseUrl,
            @DefaultValue("gpt-5-mini") String standardModel,
            @DefaultValue("gpt-5-nano") String fastModel,
            /* Sent as reasoning_effort for reasoning models; empty to omit. */
            @DefaultValue("low") String reasoningEffort,
            @DefaultValue("10s") Duration connectTimeout,
            @DefaultValue("150s") Duration readTimeout) {
    }

    public record Retry(
            @DefaultValue("2") int maxRetries,
            @DefaultValue("1s") Duration initialBackoff,
            @DefaultValue("15s") Duration maxBackoff) {
    }

    public record Limits(
            @DefaultValue("15") int discoveryPerHour,
            @DefaultValue("2") int maxConcurrentJobsPerUser,
            /* Input + output tokens per user per UTC day; 0 disables the budget. */
            @DefaultValue("300000") long dailyTokenBudget,
            @DefaultValue("10") int roadmapPerHour,
            @DefaultValue("10") int explorePerHour,
            @DefaultValue("60") int mentorPerHour) {
    }

    /** USD per one million tokens, used for cost estimates only. */
    public record Price(BigDecimal inputPerMillion, BigDecimal outputPerMillion) {
    }
}
