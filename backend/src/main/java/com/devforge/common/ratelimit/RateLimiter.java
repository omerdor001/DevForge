package com.devforge.common.ratelimit;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.devforge.common.web.RateLimitedException;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;

/**
 * In-memory token-bucket rate limiter keyed by scope and caller key (IP, email, user id).
 * Suitable for a single instance; swap the bucket store for Redis when scaling out.
 */
@Component
public class RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(2))
            .maximumSize(100_000)
            .build();

    /** Consumes one token from a per-minute budget. */
    public void consume(String scope, String key, int perMinute) {
        consume(scope, key, perMinute, Duration.ofMinutes(1));
    }

    /**
     * Consumes one token or throws {@link RateLimitedException} with the time until a token is
     * available. {@code capacity} tokens refill gradually over {@code period}.
     */
    public void consume(String scope, String key, int capacity, Duration period) {
        String bucketKey = scope + ':' + capacity + '/' + period.toSeconds() + ':' + key;
        Bucket bucket = buckets.get(bucketKey, k -> Bucket.builder()
                .addLimit(limit -> limit.capacity(capacity).refillGreedy(capacity, period))
                .build());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            // The scope says which limit was hit; the key (IP, email or user id) is not logged.
            log.warn("Rate limit exceeded: scope={}", scope);
            throw new RateLimitedException(Duration.ofNanos(probe.getNanosToWaitForRefill()));
        }
    }
}
