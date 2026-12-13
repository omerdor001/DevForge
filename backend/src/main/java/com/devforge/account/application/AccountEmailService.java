package com.devforge.account.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.devforge.account.domain.AccountToken;
import com.devforge.account.domain.AccountToken.Purpose;
import com.devforge.account.domain.User;
import com.devforge.account.infra.AccountTokenRepository;
import com.devforge.account.infra.UserRepository;
import com.devforge.common.mail.EmailSender;
import com.devforge.common.mail.EmailSender.EmailMessage;
import com.devforge.common.mail.MailConfig;
import com.devforge.common.mail.MailProperties;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.common.web.FieldValidationException;

/**
 * Email verification and password reset with single-use, expiring tokens. Tokens are 256 random
 * bits, sent only in the email link; the database stores their SHA-256 hash. Mail goes out after
 * the transaction commits, on a background thread, so neither failures nor timing leak through the
 * API (password-reset requests answer the same whether or not the address exists).
 */
@Service
public class AccountEmailService {

    public static final Duration VERIFY_TTL = Duration.ofHours(48);
    public static final Duration RESET_TTL = Duration.ofMinutes(30);
    private static final Logger log = LoggerFactory.getLogger(AccountEmailService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final AccountTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final EmailSender emailSender;
    private final TaskExecutor mailExecutor;
    private final MailProperties mail;
    private final Clock clock;

    public AccountEmailService(UserRepository users, AccountTokenRepository tokens, PasswordEncoder passwordEncoder,
            EmailSender emailSender, @Qualifier(MailConfig.EXECUTOR) TaskExecutor mailExecutor, MailProperties mail,
            Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.emailSender = emailSender;
        this.mailExecutor = mailExecutor;
        this.mail = mail;
        this.clock = clock;
    }

    /** Sends a new verification link (replacing earlier ones) unless the address is verified. */
    @Transactional
    public void sendVerification(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("Account"));
        if (user.isEmailVerified()) {
            return;
        }
        String token = issue(user.getId(), Purpose.VERIFY_EMAIL, VERIFY_TTL);
        sendAfterCommit(new EmailMessage(user.getEmail(), "Confirm your DevForge email address", """
                Hi %s,

                please confirm your email address for DevForge by opening this link:

                %s/verify-email?token=%s

                The link is valid for 48 hours. If you did not create a DevForge account, ignore this email.
                """.formatted(user.getDisplayName(), mail.baseUrl(), token)));
    }

    /** Marks the address verified. Invalid, used or expired links get one generic error. */
    @Transactional
    public void verify(String token) {
        AccountToken stored = consume(token, Purpose.VERIFY_EMAIL);
        users.findById(stored.getUserId()).ifPresent(user -> user.markEmailVerified(clock.instant()));
    }

    /** Sends a reset link if the address belongs to an account; silently does nothing otherwise. */
    @Transactional
    public void requestPasswordReset(String email) {
        users.findByEmail(User.normalizeEmail(email)).ifPresent(user -> {
            String token = issue(user.getId(), Purpose.RESET_PASSWORD, RESET_TTL);
            sendAfterCommit(new EmailMessage(user.getEmail(), "Reset your DevForge password", """
                    Hi %s,

                    someone (hopefully you) asked to reset your DevForge password. Choose a new one here:

                    %s/reset-password?token=%s

                    The link is valid for 30 minutes and works once. If you did not ask for this, ignore this
                    email: your password stays the same.
                    """.formatted(user.getDisplayName(), mail.baseUrl(), token)));
        });
    }

    /**
     * Sets a new password with a reset token. The link also proves control of the address, so the
     * email counts as verified.
     *
     * @return the account email (the session principal name), for revoking all sessions
     */
    @Transactional
    public String resetPassword(String token, String newPassword) {
        PasswordPolicy.validate(newPassword).ifPresent(message -> {
            throw new FieldValidationException("newPassword", message);
        });
        AccountToken stored = consume(token, Purpose.RESET_PASSWORD);
        User user = users.findById(stored.getUserId()).orElseThrow(() -> invalidLink());
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        user.markEmailVerified(clock.instant());
        // Other outstanding reset links stop working too.
        tokens.deleteByUserIdAndPurpose(user.getId(), Purpose.RESET_PASSWORD);
        return user.getEmail();
    }

    private String issue(UUID userId, Purpose purpose, Duration ttl) {
        tokens.deleteByUserIdAndPurpose(userId, purpose);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        tokens.save(new AccountToken(userId, purpose, hash(token), now.plus(ttl), now));
        return token;
    }

    private AccountToken consume(String token, Purpose purpose) {
        if (token == null || token.isBlank() || token.length() > 100) {
            throw invalidLink();
        }
        AccountToken stored = tokens.findByTokenHashAndPurpose(hash(token), purpose)
                .filter(t -> t.isUsable(clock.instant()))
                .orElseThrow(() -> invalidLink());
        stored.use(clock.instant());
        return stored;
    }

    private void sendAfterCommit(EmailMessage message) {
        Runnable send = () -> mailExecutor.execute(() -> {
            try {
                emailSender.send(message);
            } catch (RuntimeException e) {
                log.error("Sending email failed (subject={})", message.subject(), e);
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException invalidLink() {
        return new ApiException(ErrorCode.TOKEN_INVALID,
                "This link is invalid or has expired. Request a new one.");
    }
}
