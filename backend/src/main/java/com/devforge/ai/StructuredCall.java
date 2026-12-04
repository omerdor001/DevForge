package com.devforge.ai;

import java.util.List;
import java.util.UUID;

import com.devforge.ai.provider.ChatMessage;
import com.devforge.ai.provider.ModelTier;

/**
 * A request for structured output of type {@code T}.
 *
 * @param operation   accounting label, e.g. {@code discovery.search}
 * @param validator   domain rules applied after parsing and bean validation; return problems as
 *                    short sentences that can be sent back to the model for a repair attempt
 * @param referenceId the domain object the call belongs to (e.g. a discovery request)
 */
public record StructuredCall<T>(
        UUID userId,
        String operation,
        String promptId,
        int promptVersion,
        List<ChatMessage> messages,
        Class<T> outputType,
        ModelTier tier,
        int maxOutputTokens,
        OutputValidator<T> validator,
        UUID referenceId) {

    @FunctionalInterface
    public interface OutputValidator<T> {

        List<String> problems(T output);

        static <T> OutputValidator<T> none() {
            return output -> List.of();
        }
    }
}
