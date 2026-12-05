package com.devforge.account.api;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.account.api.AuthDtos.LoginRequest;
import com.devforge.account.api.AuthDtos.MeResponse;
import com.devforge.account.api.AuthDtos.PasswordResetConfirmRequest;
import com.devforge.account.api.AuthDtos.PasswordResetRequest;
import com.devforge.account.api.AuthDtos.RegisterRequest;
import com.devforge.account.api.AuthDtos.VerifyEmailRequest;
import com.devforge.account.application.AccountEmailService;
import com.devforge.account.application.AccountService;
import com.devforge.account.domain.User;
import com.devforge.common.config.DevForgeProperties;
import com.devforge.common.ratelimit.RateLimiter;
import com.devforge.common.security.AuthenticatedUser;
import com.devforge.common.security.ClientIp;
import com.devforge.common.security.SessionLoginService;
import com.devforge.common.security.SessionRevoker;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    /** Reset emails per address per hour; keeps the endpoint from being used to flood an inbox. */
    static final int RESETS_PER_EMAIL_PER_HOUR = 3;

    private final AccountService accountService;
    private final AccountEmailService accountEmailService;
    private final AuthenticationManager authenticationManager;
    private final SessionLoginService sessionLoginService;
    private final SessionRevoker sessionRevoker;
    private final RateLimiter rateLimiter;
    private final DevForgeProperties.RateLimit limits;

    public AuthController(AccountService accountService, AccountEmailService accountEmailService,
            AuthenticationManager authenticationManager, SessionLoginService sessionLoginService,
            SessionRevoker sessionRevoker, RateLimiter rateLimiter, DevForgeProperties properties) {
        this.accountService = accountService;
        this.accountEmailService = accountEmailService;
        this.authenticationManager = authenticationManager;
        this.sessionLoginService = sessionLoginService;
        this.sessionRevoker = sessionRevoker;
        this.rateLimiter = rateLimiter;
        this.limits = properties.rateLimit();
    }

    @GetMapping("/csrf")
    @Operation(summary = "Issue the XSRF-TOKEN cookie", description = "Call once on app start; the SPA echoes "
            + "the cookie value in the X-XSRF-TOKEN header on state-changing requests.")
    public ResponseEntity<Void> csrf(@Parameter(hidden = true) CsrfToken token) {
        // Touching the token makes the repository write the cookie.
        token.getToken();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/register")
    @Operation(summary = "Create an account and start a session")
    public ResponseEntity<MeResponse> register(@Valid @RequestBody RegisterRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        rateLimiter.consume("register-ip", ClientIp.of(request), limits.registerPerIpPerMinute());
        AuthenticatedUser principal = accountService.register(
                new AccountService.Registration(body.email(), body.password(), body.displayName()));
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        sessionLoginService.establish(authentication, request, response);
        accountEmailService.sendVerification(principal.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(MeResponse.from(accountService.get(principal.id())));
    }

    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Confirm an email address with the token from the verification email",
            description = "400 TOKEN_INVALID if the link is unknown, used or expired. Works signed in or not.")
    public void verifyEmail(@Valid @RequestBody VerifyEmailRequest body, HttpServletRequest request) {
        rateLimiter.consume("token-ip", ClientIp.of(request), limits.loginPerIpPerMinute());
        accountEmailService.verify(body.token());
    }

    @PostMapping("/password-reset")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Email a password-reset link",
            description = "Always 202, whether or not the address has an account, so it cannot be used to "
                    + "find accounts.")
    public void requestPasswordReset(@Valid @RequestBody PasswordResetRequest body, HttpServletRequest request) {
        rateLimiter.consume("reset-ip", ClientIp.of(request), limits.loginPerIpPerMinute());
        rateLimiter.consume("reset-email", User.normalizeEmail(body.email()), RESETS_PER_EMAIL_PER_HOUR,
                Duration.ofHours(1));
        accountEmailService.requestPasswordReset(body.email());
    }

    @PostMapping("/password-reset/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Set a new password with the token from the reset email",
            description = "Signs out every session of the account. 400 TOKEN_INVALID for unknown, used or "
                    + "expired links.")
    public void confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest body,
            HttpServletRequest request) {
        rateLimiter.consume("token-ip", ClientIp.of(request), limits.loginPerIpPerMinute());
        String principal = accountEmailService.resetPassword(body.token(), body.newPassword());
        sessionRevoker.revokeAll(principal);
    }

    @PostMapping("/login")
    @Operation(summary = "Start a session with email and password")
    public MeResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request,
            HttpServletResponse response) {
        String email = User.normalizeEmail(body.email());
        rateLimiter.consume("login-ip", ClientIp.of(request), limits.loginPerIpPerMinute());
        rateLimiter.consume("login-email", email, limits.loginPerEmailPerMinute());
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, body.password()));
        } catch (AuthenticationException e) {
            // Security event without personal data: the request id (MDC) links it to the access log.
            log.warn("Login failed: reason={}", e.getClass().getSimpleName());
            // Same response for unknown email, wrong password and disabled account.
            throw new ApiException(ErrorCode.BAD_CREDENTIALS, "Invalid email or password.");
        }
        sessionLoginService.establish(authentication, request, response);
        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
        return MeResponse.from(accountService.get(principal.id()));
    }

    // POST /api/v1/auth/logout is handled by Spring Security's LogoutFilter (204 No Content).
}
