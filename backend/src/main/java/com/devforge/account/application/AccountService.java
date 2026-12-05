package com.devforge.account.application;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.account.domain.User;
import com.devforge.account.infra.UserRepository;
import com.devforge.common.security.AuthenticatedUser;
import com.devforge.common.text.TextSanitizer;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.common.web.FieldValidationException;
import com.devforge.settings.application.SettingsService;

@Service
public class AccountService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final SettingsService settingsService;

    public AccountService(UserRepository users, PasswordEncoder passwordEncoder, SettingsService settingsService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.settingsService = settingsService;
    }

    public record Registration(String email, String password, String displayName) {
    }

    public record AccountView(UUID id, String email, String displayName, boolean onboardingCompleted,
            boolean emailVerified) {
    }

    /**
     * Creates a user with default settings and returns the principal to log in with.
     *
     * @throws ApiException {@code EMAIL_TAKEN} if the email is already registered
     */
    @Transactional
    public AuthenticatedUser register(Registration registration) {
        PasswordPolicy.validate(registration.password()).ifPresent(message -> {
            throw new FieldValidationException("password", message);
        });
        String displayName = TextSanitizer.singleLine(registration.displayName(), 80);
        if (displayName == null || displayName.isEmpty()) {
            throw new FieldValidationException("displayName", "must not be blank");
        }
        String email = User.normalizeEmail(registration.email());
        if (users.existsByEmail(email)) {
            throw emailTaken();
        }
        User user = new User(email, passwordEncoder.encode(registration.password()), displayName);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with a concurrent registration for the same email.
            throw emailTaken();
        }
        settingsService.createDefaults(user.getId());
        AuthenticatedUser principal = DevForgeUserDetailsService.toPrincipal(user);
        principal.eraseCredentials();
        return principal;
    }

    @Transactional(readOnly = true)
    public AccountView get(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("Account"));
        return new AccountView(user.getId(), user.getEmail(), user.getDisplayName(), user.isOnboardingCompleted(),
                user.isEmailVerified());
    }

    @Transactional
    public void markOnboardingCompleted(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("Account"));
        if (!user.isOnboardingCompleted()) {
            user.completeOnboarding();
        }
    }

    /**
     * Changes the password after re-verifying the current one.
     *
     * @return the account email (the session principal name), for revoking other sessions
     */
    @Transactional
    public String changePassword(UUID userId, String currentPassword, String newPassword) {
        User user = requireWithPassword(userId, currentPassword, "currentPassword");
        PasswordPolicy.validate(newPassword).ifPresent(message -> {
            throw new FieldValidationException("newPassword", message);
        });
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        return user.getEmail();
    }

    /**
     * Permanently deletes the account; all user-owned rows are removed by ON DELETE CASCADE.
     *
     * @return the account email (the session principal name), for revoking sessions
     */
    @Transactional
    public String deleteAccount(UUID userId, String password) {
        User user = requireWithPassword(userId, password, "password");
        users.delete(user);
        return user.getEmail();
    }

    private User requireWithPassword(UUID userId, String password, String field) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("Account"));
        if (password == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new FieldValidationException(field, "is incorrect");
        }
        return user;
    }

    private static ApiException emailTaken() {
        return new ApiException(ErrorCode.EMAIL_TAKEN, "An account with this email already exists.");
    }
}
