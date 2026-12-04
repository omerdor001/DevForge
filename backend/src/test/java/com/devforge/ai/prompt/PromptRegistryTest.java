package com.devforge.ai.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

class PromptRegistryTest {

    private final PromptRegistry registry = new PromptRegistry();

    @Test
    void loadsVersionedTemplatesFromTheClasspath() {
        assertThat(registry.has("discovery", 1, "system")).isTrue();
        assertThat(registry.has("discovery", 1, "search")).isTrue();
        assertThat(registry.has("discovery", 99, "search")).isFalse();
    }

    @Test
    void rendersPlaceholdersWithoutReinterpretingValues() {
        String rendered = registry.render("discovery", 1, "search", Map.of(
                "query", "Build {{profile}} $1 \\ things",
                "filters", "- None",
                "profile", "- Experience level: Beginner",
                "angles", "- a learning tool",
                "count", "4"));

        // User text is inserted literally: placeholders and regex tokens inside it stay as typed.
        assertThat(rendered).contains("<user_request>\nBuild {{profile}} $1 \\ things\n</user_request>")
                .contains("Return 4 ideas.")
                .doesNotContain("{{query}}");
    }

    @Test
    void missingVariablesFailLoudly() {
        assertThatThrownBy(() -> registry.render("discovery", 1, "search", Map.of("query", "x")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("{{filters}}");
        assertThatThrownBy(() -> registry.render("discovery", 7, "search", Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Missing prompt template");
    }
}
