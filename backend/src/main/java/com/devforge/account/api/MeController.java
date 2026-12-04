package com.devforge.account.api;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.account.api.AuthDtos.MeResponse;
import com.devforge.account.application.AccountService;
import com.devforge.common.ratelimit.RateLimiter;
import com.devforge.common.security.AuthenticatedUser;
import com.devforge.common.security.SessionRevoker;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Account")
public class MeController {

    /** Password re-verification attempts per user per minute. */
    private static final int PASSWORD_CHECKS_PER_MINUTE = 5;

    private final AccountService accountService;
    private final SessionRevoker sessionRevoker;
    private final RateLimiter rateLimiter;

    public MeController(AccountService accountService, SessionRevoker sessionRevoker, RateLimiter rateLimiter) {
        this.accountService = accountService;
        this.sessionRevoker = sessionRevoker;
        this.rateLimiter = rateLimiter;
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 128) String currentPassword,
            @NotBlank @Size(max = 128) String newPassword) {
    }

    public record DeleteAccountRequest(@NotBlank @Size(max = 128) String password) {
    }

    @GetMapping
    @Operation(summary = "The current user")
    public MeResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return MeResponse.from(accountService.get(user.id()));
    }

    @PutMapping("/password")
    @Operation(summary = "Change the password", description = "Requires the current password. Signs out "
            + "every other session of this account; the current session stays signed in.")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ChangePasswordRequest body, HttpServletRequest request) {
        rateLimiter.consume("password-check", user.id().toString(), PASSWORD_CHECKS_PER_MINUTE);
        String principal = accountService.changePassword(user.id(), body.currentPassword(), body.newPassword());
        HttpSession session = request.getSession(false);
        sessionRevoker.revokeOthers(principal, session == null ? null : session.getId());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    @Operation(summary = "Permanently delete the account and all its data", description = "Requires the "
            + "password. Ends every session of this account.")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody DeleteAccountRequest body, HttpServletRequest request, HttpServletResponse response) {
        rateLimiter.consume("password-check", user.id().toString(), PASSWORD_CHECKS_PER_MINUTE);
        String principal = accountService.deleteAccount(user.id(), body.password());
        sessionRevoker.revokeAll(principal);
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        new CookieClearingLogoutHandler("DEVFORGE_SESSION").logout(request, response, null);
        return ResponseEntity.noContent().build();
    }
}
