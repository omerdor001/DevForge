package com.devforge.account.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

    @Test
    void acceptsLongUncommonPasswords() {
        assertThat(PasswordPolicy.validate("correct-horse-battery")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "short", "123456789"})
    void rejectsShortPasswords(String password) {
        assertThat(PasswordPolicy.validate(password)).contains("must be at least 10 characters");
    }

    @Test
    void rejectsNull() {
        assertThat(PasswordPolicy.validate(null)).isPresent();
    }

    @Test
    void rejectsCommonPasswordsCaseInsensitively() {
        assertThat(PasswordPolicy.validate("Password123")).isPresent();
        assertThat(PasswordPolicy.validate("          ")).isPresent();
    }

    @Test
    void rejectsOverlongPasswords() {
        assertThat(PasswordPolicy.validate("a".repeat(129))).contains("must be at most 128 characters");
    }
}
