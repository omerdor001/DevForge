package com.devforge.ai;

import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;

/** An AI operation failed in a way the user can be told about (message is user-safe). */
public class AiException extends ApiException {

    public AiException(ErrorCode code, String message) {
        super(code, message);
    }

    public static AiException notConfigured() {
        return new AiException(ErrorCode.AI_PROVIDER_NOT_CONFIGURED,
                "AI features are not configured on this server. Set OPENAI_API_KEY to enable them.");
    }

    public static AiException unavailable() {
        return new AiException(ErrorCode.AI_PROVIDER_UNAVAILABLE,
                "The AI service is temporarily unavailable. Please try again in a moment.");
    }

    public static AiException invalidOutput() {
        return new AiException(ErrorCode.AI_INVALID_OUTPUT,
                "The AI returned an unusable answer. Please try again.");
    }

    public static AiException refused() {
        return new AiException(ErrorCode.AI_REFUSED,
                "The AI declined this request. Try rephrasing it.");
    }

    public static AiException budgetExceeded() {
        return new AiException(ErrorCode.AI_BUDGET_EXCEEDED,
                "You've reached today's AI usage limit. It resets at midnight UTC.");
    }
}
