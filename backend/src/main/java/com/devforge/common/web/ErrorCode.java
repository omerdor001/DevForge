package com.devforge.common.web;

import org.springframework.http.HttpStatus;

/**
 * Stable, machine-readable error codes returned in the {@code code} property of every
 * problem response. Clients should branch on these, never on human-readable messages.
 */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
    BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    CSRF_INVALID(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
    EMAIL_TAKEN(HttpStatus.CONFLICT),
    TOKEN_INVALID(HttpStatus.BAD_REQUEST),
    CONFLICT_VERSION(HttpStatus.CONFLICT),
    JOB_RUNNING(HttpStatus.CONFLICT),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    TOO_MANY_JOBS(HttpStatus.TOO_MANY_REQUESTS),
    AI_BUDGET_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS),
    AI_INVALID_OUTPUT(HttpStatus.BAD_GATEWAY),
    AI_REFUSED(HttpStatus.UNPROCESSABLE_CONTENT),
    AI_PROVIDER_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE),
    GITHUB_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE),
    GITHUB_EXPORT_FAILED(HttpStatus.BAD_GATEWAY),
    AI_PROVIDER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    JOB_INTERRUPTED(HttpStatus.SERVICE_UNAVAILABLE),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    public static ErrorCode fromStatus(int status) {
        return switch (status) {
            case 400 -> MALFORMED_REQUEST;
            case 401 -> UNAUTHENTICATED;
            case 403 -> FORBIDDEN;
            case 404 -> NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 409 -> CONFLICT_VERSION;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            case 429 -> RATE_LIMITED;
            default -> INTERNAL_ERROR;
        };
    }
}
