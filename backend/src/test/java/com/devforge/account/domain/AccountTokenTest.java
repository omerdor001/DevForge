package com.devforge.account.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.devforge.account.domain.AccountToken.Purpose;

class AccountTokenTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");

    private static AccountToken token(Duration ttl) {
        return new AccountToken(UUID.randomUUID(), Purpose.RESET_PASSWORD, "hash", NOW.plus(ttl), NOW);
    }

    @Test
    void usableUntilItExpires() {
        AccountToken token = token(Duration.ofMinutes(30));
        assertThat(token.isUsable(NOW)).isTrue();
        assertThat(token.isUsable(NOW.plus(Duration.ofMinutes(29)))).isTrue();
        assertThat(token.isUsable(NOW.plus(Duration.ofMinutes(30)))).isFalse();
    }

    @Test
    void usableOnlyOnce() {
        AccountToken token = token(Duration.ofHours(1));
        token.use(NOW);
        assertThat(token.isUsable(NOW)).isFalse();
    }
}
