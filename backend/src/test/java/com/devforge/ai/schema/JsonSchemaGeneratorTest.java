package com.devforge.ai.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import com.devforge.discovery.application.DiscoveryOutput;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

class JsonSchemaGeneratorTest {

    enum Colour { RED, GREEN }

    @AiDescription("A sample")
    record Child(String name, int count) {
    }

    record Sample(
            @AiDescription("The title") String title,
            @Nullable String note,
            @Nullable Colour colour,
            List<Child> children,
            boolean flag,
            Integer total) {
    }

    @Test
    void producesStrictModeObjectSchemas() {
        ObjectNode schema = JsonSchemaGenerator.schemaFor(Sample.class);

        assertThat(schema.path("type").asString()).isEqualTo("object");
        assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(schema.path("required").valueStream().map(JsonNode::asString))
                .containsExactly("title", "note", "colour", "children", "flag", "total");
        JsonNode properties = schema.path("properties");
        assertThat(properties.path("title").path("description").asString()).isEqualTo("The title");
        assertThat(properties.path("flag").path("type").asString()).isEqualTo("boolean");
        assertThat(properties.path("total").path("type").asString()).isEqualTo("integer");

        JsonNode child = properties.path("children").path("items");
        assertThat(child.path("description").asString()).isEqualTo("A sample");
        assertThat(child.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(child.path("required").size()).isEqualTo(2);
    }

    @Test
    void nullableValuesBecomeUnionsWithNull() {
        JsonNode properties = JsonSchemaGenerator.schemaFor(Sample.class).path("properties");

        assertThat(properties.path("note").path("type").valueStream().map(JsonNode::asString))
                .containsExactly("string", "null");
        assertThat(properties.path("colour").path("enum").valueStream().map(n -> n.isNull() ? null : n.asString()))
                .containsExactly("RED", "GREEN", null);
    }

    @Test
    void returnsDefensiveCopies() {
        JsonSchemaGenerator.schemaFor(Sample.class).put("type", "tampered");

        assertThat(JsonSchemaGenerator.schemaFor(Sample.class).path("type").asString()).isEqualTo("object");
    }

    @Test
    void supportsTheDiscoveryOutputContract() {
        JsonNode ideas = JsonSchemaGenerator.schemaFor(DiscoveryOutput.class).path("properties").path("ideas");

        assertThat(ideas.path("type").asString()).isEqualTo("array");
        assertThat(ideas.path("items").path("properties").path("difficulty").path("enum").size()).isEqualTo(4);
        assertThat(ideas.path("items").path("properties").path("stack").path("items").path("properties")
                .path("role").path("enum").size()).isEqualTo(8);
    }

    @Test
    void rejectsUnsupportedTypes() {
        record Bad(java.time.Instant when) {
        }
        assertThatThrownBy(() -> JsonSchemaGenerator.schemaFor(Bad.class))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> JsonSchemaGenerator.schemaFor(String.class))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
