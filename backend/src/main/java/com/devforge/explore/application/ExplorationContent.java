package com.devforge.explore.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.common.text.TextSanitizer;
import com.devforge.idea.domain.Complexity;
import com.devforge.idea.domain.Difficulty;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/** What is stored as an exploration's input and content (JSON), and how AI text is sanitised. */
public final class ExplorationContent {

    /** Longest string kept from model output; longer text is truncated. */
    static final int MAX_TEXT = 2000;

    private ExplorationContent() {
    }

    /** Input of a stack experiment: the stacks the user asked for (empty: the model suggests). */
    public record StackInput(List<List<String>> stacks) {
    }

    /** An idea as it was when compared, so the comparison stays readable if the idea changes or goes. */
    public record ComparedIdea(
            String key,
            UUID ideaId,
            String title,
            String summary,
            Difficulty difficulty,
            ProjectDuration duration,
            int estimatedHours,
            Complexity complexity,
            List<String> mainTechnologies) {
    }

    public record Comparison(List<ComparedIdea> ideas, CompareOutput assessment) {
    }

    public record StackExperiment(boolean suggested, StackOutput result) {
    }

    /**
     * Sanitises every string in a JSON tree in place (like all other stored AI text): control
     * characters removed, line endings unified, length capped. Enum values pass through unchanged.
     * The frontend renders the text as plain text.
     */
    static JsonNode sanitize(JsonNode node) {
        if (node instanceof ObjectNode object) {
            List<Map.Entry<String, JsonNode>> entries = new ArrayList<>(object.properties());
            for (Map.Entry<String, JsonNode> entry : entries) {
                JsonNode value = entry.getValue();
                if (value.isString()) {
                    object.put(entry.getKey(), clean(value.stringValue()));
                } else {
                    sanitize(value);
                }
            }
        } else if (node instanceof ArrayNode array) {
            for (int i = 0; i < array.size(); i++) {
                JsonNode value = array.get(i);
                if (value.isString()) {
                    array.set(i, JsonNodeFactory.instance.stringNode(clean(value.stringValue())));
                } else {
                    sanitize(value);
                }
            }
        }
        return node;
    }

    private static String clean(@Nullable String value) {
        String cleaned = TextSanitizer.multiLine(value, MAX_TEXT);
        return cleaned == null ? "" : cleaned;
    }
}
