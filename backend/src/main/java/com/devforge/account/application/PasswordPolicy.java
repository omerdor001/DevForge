package com.devforge.account.application;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Minimal password policy (NIST 800-63B style): length rather than composition rules, plus a
 * small deny-list of very common passwords.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_LENGTH = 128;

    private static final Set<String> COMMON = Set.of(
            "password", "password1", "password12", "password123", "password1234", "1234567890",
            "12345678910", "qwertyuiop", "qwerty1234", "iloveyou12", "letmein123", "welcome123",
            "admin12345", "abc1234567", "passw0rd12", "football12", "baseball12", "monkey1234",
            "devforge123", "changeme12", "1q2w3e4r5t", "qwertyuiop1", "0987654321", "1111111111");

    private PasswordPolicy() {
    }

    /** Returns a user-facing violation message, or empty when the password is acceptable. */
    public static Optional<String> validate(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            return Optional.of("must be at least " + MIN_LENGTH + " characters");
        }
        if (password.length() > MAX_LENGTH) {
            return Optional.of("must be at most " + MAX_LENGTH + " characters");
        }
        if (password.isBlank() || COMMON.contains(password.toLowerCase(Locale.ROOT))) {
            return Optional.of("is too common; choose a less predictable password");
        }
        return Optional.empty();
    }
}
