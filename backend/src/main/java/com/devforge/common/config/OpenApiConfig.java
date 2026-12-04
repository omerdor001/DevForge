package com.devforge.common.config;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI devForgeOpenApi() {
        return new OpenAPI().info(new Info()
                .title("DevForge API")
                .version("v1")
                .description("""
                        Session-cookie authenticated API. State-changing requests must send the \
                        X-XSRF-TOKEN header with the value of the XSRF-TOKEN cookie \
                        (obtain it via GET /api/v1/auth/csrf). Errors follow RFC 9457 \
                        (application/problem+json) with a stable `code` property."""));
    }

    /**
     * Convention: every property of a response DTO is always present (fields that can be absent
     * are modelled as explicit nullable types). springdoc cannot infer that from records, so mark
     * them required; generated clients then get non-optional fields. Response DTOs are the
     * {@code *Response} schemas plus the records they contain (e.g. exploration results), except
     * records that are also used in requests, where omitted fields are allowed.
     */
    @Bean
    OpenApiCustomizer responseFieldsRequired() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            Map<String, Schema> schemas = openApi.getComponents().getSchemas();
            for (Schema<?> schema : schemas.values()) {
                if (schema.getProperties() != null) {
                    schema.getProperties().replaceAll((name, property) -> nullableRef(property));
                }
            }
            Set<String> bodies = requestBodySchemas(openApi);
            Set<String> responses = reachable(schemas, name -> name.endsWith("Response"));
            Set<String> requests = reachable(schemas, name -> name.endsWith("Request") || bodies.contains(name));
            for (String name : responses) {
                Schema<?> schema = schemas.get(name);
                if (schema.getProperties() != null && (name.endsWith("Response") || !requests.contains(name))) {
                    schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
                }
            }
        };
    }

    /** Schemas used directly as request bodies (some, like WizardConfig, are not named *Request). */
    private static Set<String> requestBodySchemas(OpenAPI openApi) {
        Deque<String> found = new ArrayDeque<>();
        if (openApi.getPaths() != null) {
            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {
                if (operation.getRequestBody() != null && operation.getRequestBody().getContent() != null) {
                    operation.getRequestBody().getContent().values()
                            .forEach(media -> collectRefs(media.getSchema(), found));
                }
            }));
        }
        return new HashSet<>(found);
    }

    /** Schema names matching {@code roots} plus every schema they reference, transitively. */
    @SuppressWarnings("rawtypes")
    private static Set<String> reachable(Map<String, Schema> schemas, Predicate<String> roots) {
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        schemas.keySet().stream().filter(roots).forEach(queue::add);
        while (!queue.isEmpty()) {
            String name = queue.poll();
            if (!seen.add(name) || !schemas.containsKey(name)) {
                continue;
            }
            collectRefs(schemas.get(name), queue);
        }
        return seen;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void collectRefs(Schema schema, Deque<String> out) {
        if (schema == null) {
            return;
        }
        if (schema.get$ref() != null) {
            String ref = schema.get$ref();
            out.add(ref.substring(ref.lastIndexOf('/') + 1));
        }
        if (schema.getProperties() != null) {
            ((Map<String, Schema>) schema.getProperties()).values().forEach(p -> collectRefs(p, out));
        }
        collectRefs(schema.getItems(), out);
        if (schema.getAnyOf() != null) {
            ((List<Schema>) schema.getAnyOf()).forEach(s -> collectRefs(s, out));
        }
        if (schema.getOneOf() != null) {
            ((List<Schema>) schema.getOneOf()).forEach(s -> collectRefs(s, out));
        }
        if (schema.getAllOf() != null) {
            ((List<Schema>) schema.getAllOf()).forEach(s -> collectRefs(s, out));
        }
        if (schema.getAdditionalProperties() instanceof Schema additional) {
            collectRefs(additional, out);
        }
    }

    /**
     * springdoc renders {@code @Schema(nullable = true)} on an object-typed property as
     * {@code {"type": "null", "$ref": ...}}, which generators read as just the reference. Rewrite it
     * to the OpenAPI 3.1 union {@code anyOf: [{$ref}, {type: null}]}.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Schema nullableRef(Schema property) {
        boolean nullType = property.getTypes() != null && property.getTypes().contains("null");
        if (property.get$ref() == null || !nullType) {
            return property;
        }
        Schema reference = new Schema().$ref(property.get$ref());
        Schema nullSchema = new Schema();
        nullSchema.setTypes(new LinkedHashSet<>(List.of("null")));
        Schema union = new Schema();
        union.setAnyOf(new ArrayList<>(List.of(reference, nullSchema)));
        union.setDescription(property.getDescription());
        return union;
    }
}
