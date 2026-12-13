package com.devforge.ai;

import java.util.List;
import java.util.UUID;

import com.devforge.ai.provider.ChatMessage;
import com.devforge.ai.provider.ModelTier;

/**
 * A request for free-text output (for example a mentor answer or a summary).
 *
 * @param operation   accounting label, e.g. {@code mentor.chat}
 * @param referenceId the domain object the call belongs to (e.g. a conversation)
 */
public record TextCall(
        UUID userId,
        String operation,
        String promptId,
        int promptVersion,
        List<ChatMessage> messages,
        ModelTier tier,
        int maxOutputTokens,
        UUID referenceId) {
}
