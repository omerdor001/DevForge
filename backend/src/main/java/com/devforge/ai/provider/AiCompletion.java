package com.devforge.ai.provider;

import org.jspecify.annotations.Nullable;

/** The provider's answer plus the accounting data every call must report. */
public record AiCompletion(
        @Nullable String content,
        String model,
        int inputTokens,
        int outputTokens,
        FinishReason finishReason,
        @Nullable String refusal) {

    public enum FinishReason {
        /** Completed normally. */
        STOP,
        /** Hit the output token limit: content is truncated. */
        LENGTH,
        /** The model declined (see {@code refusal}). */
        REFUSAL,
        /** Content filter or anything else unexpected. */
        OTHER
    }
}
