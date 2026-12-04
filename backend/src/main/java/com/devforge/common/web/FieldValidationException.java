package com.devforge.common.web;

import java.util.List;

/**
 * A validation failure detected in the service layer (rules that bean validation cannot express).
 * Rendered exactly like a request-body validation failure.
 */
public class FieldValidationException extends ApiException {

    private final List<Problems.FieldError> errors;

    public FieldValidationException(String field, String message) {
        super(ErrorCode.VALIDATION_FAILED, field + " " + message);
        this.errors = List.of(new Problems.FieldError(field, message));
    }

    public List<Problems.FieldError> errors() {
        return errors;
    }
}
