package com.devforge.ai.provider;

import java.util.List;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.JsonNode;

/**
 * One model call.
 *
 * @param schemaName  name for the structured-output schema (ignored for free text)
 * @param jsonSchema  strict JSON Schema the output must follow, or {@code null} for free text
 */
public record AiCompletionRequest(
        ModelTier tier,
        List<ChatMessage> messages,
        @Nullable String schemaName,
        @Nullable JsonNode jsonSchema,
        int maxOutputTokens) {
}
