package com.devforge.ai.provider;

/**
 * A large-language-model backend. Implementations perform exactly one HTTP call per invocation;
 * retries, validation, budgets and usage accounting live in {@link com.devforge.ai.AiGateway}, so a
 * new provider only has to translate requests and responses.
 */
public interface AIProvider {

    /** Stable identifier used in configuration and usage records, e.g. {@code openai}. */
    String id();

    /** False when credentials are missing; callers then fail fast with AI_PROVIDER_NOT_CONFIGURED. */
    boolean isConfigured();

    /** Model name the provider will use for a tier (recorded with usage). */
    String modelFor(ModelTier tier);

    /**
     * @throws AiProviderException on transport or provider errors ({@link AiProviderException#isTransient()}
     *         tells the caller whether retrying may help)
     */
    AiCompletion complete(AiCompletionRequest request);
}
