package com.devforge.ai.provider;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.devforge.ai.AiProperties;
import com.devforge.ai.provider.AiCompletion.FinishReason;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * OpenAI Chat Completions with Structured Outputs ({@code response_format: json_schema, strict}).
 * The API key comes from configuration (environment) and is only ever placed in the
 * Authorization header.
 */
@Component
public class OpenAIProvider implements AIProvider {

    private static final Logger log = LoggerFactory.getLogger(OpenAIProvider.class);

    private final AiProperties.OpenAi config;
    private final JsonMapper jsonMapper;
    private final RestClient restClient;

    public OpenAIProvider(AiProperties properties, JsonMapper jsonMapper) {
        this.config = properties.openai();
        this.jsonMapper = jsonMapper;
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(config.connectTimeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(config.readTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(config.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public String id() {
        return "openai";
    }

    @Override
    public boolean isConfigured() {
        return config.apiKey() != null && !config.apiKey().isBlank();
    }

    @Override
    public String modelFor(ModelTier tier) {
        return tier == ModelTier.FAST ? config.fastModel() : config.standardModel();
    }

    @Override
    public AiCompletion complete(AiCompletionRequest request) {
        String body = jsonMapper.writeValueAsString(requestBody(request));
        try {
            return restClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + config.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((httpRequest, response) -> {
                        int status = response.getStatusCode().value();
                        String payload = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        if (status >= 200 && status < 300) {
                            return parse(payload);
                        }
                        throw failure(status, response.getHeaders(), payload);
                    });
        } catch (ResourceAccessException e) {
            // Connect/read timeouts and I/O failures.
            throw new AiProviderException("OpenAI request failed: " + e.getClass().getSimpleName(), true, null, e);
        }
    }

    private Map<String, Object> requestBody(AiCompletionRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", modelFor(request.tier()));
        body.put("messages", request.messages().stream()
                .map(m -> Map.of("role", m.role().name().toLowerCase(Locale.ROOT), "content", m.content()))
                .toList());
        body.put("max_completion_tokens", request.maxOutputTokens());
        if (config.reasoningEffort() != null && !config.reasoningEffort().isBlank()) {
            body.put("reasoning_effort", config.reasoningEffort());
        }
        if (request.jsonSchema() != null) {
            body.put("response_format", Map.of(
                    "type", "json_schema",
                    "json_schema", Map.of(
                            "name", request.schemaName() == null ? "output" : request.schemaName(),
                            "strict", true,
                            "schema", request.jsonSchema())));
        }
        return body;
    }

    private AiCompletion parse(String payload) throws IOException {
        JsonNode root = jsonMapper.readTree(payload);
        JsonNode choice = root.path("choices").path(0);
        JsonNode message = choice.path("message");
        String refusal = textOrNull(message.path("refusal"));
        FinishReason finish = switch (choice.path("finish_reason").asString("")) {
            case "stop" -> refusal != null ? FinishReason.REFUSAL : FinishReason.STOP;
            case "length" -> FinishReason.LENGTH;
            default -> refusal != null ? FinishReason.REFUSAL : FinishReason.OTHER;
        };
        JsonNode usage = root.path("usage");
        return new AiCompletion(
                textOrNull(message.path("content")),
                root.path("model").asString(config.standardModel()),
                usage.path("prompt_tokens").asInt(0),
                usage.path("completion_tokens").asInt(0),
                finish,
                refusal);
    }

    private static @Nullable String textOrNull(JsonNode node) {
        return node.isString() ? node.asString() : null;
    }

    private AiProviderException failure(int status, HttpHeaders headers, String payload) {
        // Log the provider's error type/code but not the payload body (it may echo request content).
        String errorType = "unknown";
        try {
            JsonNode error = jsonMapper.readTree(payload).path("error");
            errorType = error.path("type").asString("") + "/" + error.path("code").asString("");
        } catch (RuntimeException ignored) {
            // Non-JSON error body.
        }
        boolean transientFailure = status == 408 || status == 409 || status == 429 || status >= 500;
        if (status == 401 || status == 403) {
            log.warn("OpenAI rejected the credentials (HTTP {}). Check OPENAI_API_KEY.", status);
        }
        return new AiProviderException("OpenAI HTTP " + status + " (" + errorType + ")", transientFailure,
                retryAfter(headers), null);
    }

    private static @Nullable Duration retryAfter(HttpHeaders headers) {
        List<String> ms = headers.get("retry-after-ms");
        try {
            if (ms != null && !ms.isEmpty()) {
                return Duration.ofMillis(Long.parseLong(ms.getFirst().trim()));
            }
            String seconds = headers.getFirst(HttpHeaders.RETRY_AFTER);
            return seconds == null ? null : Duration.ofSeconds(Long.parseLong(seconds.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
