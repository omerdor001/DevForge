package com.devforge.common.web;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * Factory for RFC 9457 problem responses carrying the DevForge {@code code} extension property
 * (and {@code errors} for validation failures).
 */
public final class Problems {

    public static final String TYPE_PREFIX = "https://devforge.dev/problems/";

    private Problems() {
    }

    public static ProblemDetail of(ErrorCode code, String detail) {
        return of(code.status(), code, detail);
    }

    public static ProblemDetail of(HttpStatusCode status, ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(TYPE_PREFIX + code.name().toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setProperty("code", code.name());
        return problem;
    }

    public static ProblemDetail validation(List<FieldError> errors) {
        ProblemDetail problem = of(ErrorCode.VALIDATION_FAILED, "One or more fields are invalid.");
        problem.setProperty("errors", errors);
        return problem;
    }

    public record FieldError(String field, String message) {
    }
}
