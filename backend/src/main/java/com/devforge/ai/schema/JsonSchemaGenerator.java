package com.devforge.ai.schema;

import java.lang.reflect.AnnotatedType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Derives a JSON Schema in the subset accepted by OpenAI Structured Outputs (strict mode) from a
 * Java record type, so the Java output type is the single source of truth for the AI contract.
 *
 * <p>Rules: every record becomes an object with all components {@code required} and
 * {@code additionalProperties: false}; optional values are expressed as unions with {@code null}
 * (components annotated with jspecify {@link Nullable}). Size limits are deliberately not emitted;
 * they are enforced by server-side validation after parsing.
 */
public final class JsonSchemaGenerator {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final Map<Class<?>, ObjectNode> CACHE = new ConcurrentHashMap<>();

    private JsonSchemaGenerator() {
    }

    public static ObjectNode schemaFor(Class<?> recordType) {
        return CACHE.computeIfAbsent(recordType, type -> objectSchema(type, new HashSet<>())).deepCopy();
    }

    private static ObjectNode objectSchema(Class<?> type, Set<Class<?>> visiting) {
        if (!type.isRecord()) {
            throw new IllegalArgumentException(type.getName() + " is not a record");
        }
        if (!visiting.add(type)) {
            throw new IllegalArgumentException("Recursive type not supported: " + type.getName());
        }
        ObjectNode schema = NODES.objectNode();
        schema.put("type", "object");
        AiDescription typeDescription = type.getAnnotation(AiDescription.class);
        if (typeDescription != null) {
            schema.put("description", typeDescription.value());
        }
        ObjectNode properties = schema.putObject("properties");
        ArrayNode required = schema.putArray("required");
        for (RecordComponent component : type.getRecordComponents()) {
            ObjectNode property = typeSchema(component.getGenericType(), visiting);
            AiDescription description = component.getAnnotation(AiDescription.class);
            if (description != null) {
                property.put("description", description.value());
            }
            if (isNullable(component.getAnnotatedType())) {
                makeNullable(property);
            }
            properties.set(component.getName(), property);
            required.add(component.getName());
        }
        schema.put("additionalProperties", false);
        visiting.remove(type);
        return schema;
    }

    private static ObjectNode typeSchema(Type type, Set<Class<?>> visiting) {
        if (type instanceof ParameterizedType parameterized
                && parameterized.getRawType() instanceof Class<?> raw
                && Collection.class.isAssignableFrom(raw)) {
            ObjectNode array = NODES.objectNode();
            array.put("type", "array");
            array.set("items", typeSchema(parameterized.getActualTypeArguments()[0], visiting));
            return array;
        }
        if (!(type instanceof Class<?> cls)) {
            throw new IllegalArgumentException("Unsupported type in AI schema: " + type);
        }
        ObjectNode node = NODES.objectNode();
        if (cls == String.class) {
            node.put("type", "string");
        } else if (cls == Integer.class || cls == int.class || cls == Long.class || cls == long.class) {
            node.put("type", "integer");
        } else if (cls == Double.class || cls == double.class) {
            node.put("type", "number");
        } else if (cls == Boolean.class || cls == boolean.class) {
            node.put("type", "boolean");
        } else if (cls.isEnum()) {
            node.put("type", "string");
            ArrayNode values = node.putArray("enum");
            for (Object constant : cls.getEnumConstants()) {
                values.add(((Enum<?>) constant).name());
            }
        } else if (cls.isRecord()) {
            return objectSchema(cls, visiting);
        } else {
            throw new IllegalArgumentException("Unsupported type in AI schema: " + cls.getName());
        }
        return node;
    }

    private static boolean isNullable(AnnotatedType annotatedType) {
        return annotatedType.isAnnotationPresent(Nullable.class);
    }

    private static void makeNullable(ObjectNode property) {
        String type = property.path("type").asString();
        ArrayNode union = NODES.arrayNode().add(type).add("null");
        property.set("type", union);
        if (property.has("enum")) {
            ((ArrayNode) property.get("enum")).addNull();
        }
    }
}
