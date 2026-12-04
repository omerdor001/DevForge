package com.devforge.account.api;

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
import org.springframework.web.bind.annotation.RestController;

import com.devforge.account.api.AuthDtos.LoginRequest;
import com.devforge.account.api.AuthDtos.MeResponse;
import com.devforge.account.api.AuthDtos.RegisterRequest;
import com.devforge.account.application.AccountService;
import com.devforge.account.domain.User;
import com.devforge.common.config.DevForgeProperties;
import com.devforge.common.ratelimit.RateLimiter;
import com.devforge.common.security.AuthenticatedUser;
import com.devforge.common.security.ClientIp;
import com.devforge.common.security.SessionLoginService;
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

    private final AccountService accountService;
    private final AuthenticationManager authenticationManager;
    private final SessionLoginService sessionLoginService;
    private final RateLimiter rateLimiter;
    private final DevForgeProperties.RateLimit limits;

    public AuthController(AccountService accountService, AuthenticationManager authenticationManager,
            SessionLoginService sessionLoginService, RateLimiter rateLimiter, DevForgeProperties properties) {
        this.accountService = accountService;
        this.authenticationManager = authenticationManager;
        this.sessionLoginService = sessionLoginService;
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
        return ResponseEntity.status(HttpStatus.CREATED).body(MeResponse.from(accountService.get(principal.id())));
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
