package com.devforge.ai.provider;

import java.time.Duration;

import org.jspecify.annotations.Nullable;

/**
 * A failed provider call. Messages are for logs only and never contain prompts, completions or
 * credentials.
 */
public class AiProviderException extends RuntimeException {

    private final boolean transientFailure;
    private final @Nullable Duration retryAfter;

    public AiProviderException(String message, boolean transientFailure, @Nullable Duration retryAfter,
            @Nullable Throwable cause) {
        super(message, cause);
        this.transientFailure = transientFailure;
        this.retryAfter = retryAfter;
    }

    /** Rate limiting, 5xx responses, timeouts and I/O errors: retrying may succeed. */
    public boolean isTransient() {
        return transientFailure;
    }

    public @Nullable Duration retryAfter() {
        return retryAfter;
    }
}
