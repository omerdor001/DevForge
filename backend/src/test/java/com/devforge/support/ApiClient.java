package com.devforge.support;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Minimal browser-like HTTP client for integration tests: keeps cookies and, like the SPA, echoes
 * the {@code XSRF-TOKEN} cookie in the {@code X-XSRF-TOKEN} header on state-changing requests.
 */
public final class ApiClient {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final String baseUrl;
    private final HttpClient http = HttpClient.newHttpClient();
    private final Map<String, String> cookies = new LinkedHashMap<>();
    private boolean sendCsrfHeader = true;

    ApiClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public record Response(int status, JsonNode body, HttpHeaders headers, String rawBody) {

        public String header(String name) {
            return headers.firstValue(name).orElse(null);
        }

        public String code() {
            return body == null ? null : body.path("code").asString();
        }
    }

    public static String json(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return JSON.writeValueAsString(map);
    }

    public ApiClient withoutCsrfHeader() {
        this.sendCsrfHeader = false;
        return this;
    }

    public String cookie(String name) {
        return cookies.get(name);
    }

    public void fetchCsrf() {
        Response response = get("/api/v1/auth/csrf");
        if (response.status() != 204 || cookie("XSRF-TOKEN") == null) {
            throw new IllegalStateException("CSRF bootstrap failed: " + response);
        }
    }

    public Response get(String path) {
        return send("GET", path, null);
    }

    public Response post(String path, String body) {
        return send("POST", path, body);
    }

    public Response put(String path, String body) {
        return send("PUT", path, body);
    }

    public Response delete(String path, String body) {
        return send("DELETE", path, body);
    }

    public Response send(String method, String path, String body) {
        return send(method, path, body, "application/json, application/problem+json");
    }

    /** A GET for a non-JSON resource (e.g. a download); only JSON bodies are parsed. */
    public Response getAccepting(String path, String accept) {
        return send("GET", path, null, accept);
    }

    private Response send(String method, String path, String body, String accept) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body))
                .header("Accept", accept);
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        if (!cookies.isEmpty()) {
            builder.header("Cookie", cookies.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining("; ")));
        }
        if (sendCsrfHeader && !"GET".equals(method) && cookies.containsKey("XSRF-TOKEN")) {
            builder.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
        }
        try {
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            storeCookies(response.headers().allValues("Set-Cookie"));
            String raw = response.body();
            boolean json = response.headers().firstValue("Content-Type").orElse("").contains("json");
            JsonNode node = raw == null || raw.isBlank() || !json ? null : JSON.readTree(raw);
            return new Response(response.statusCode(), node, response.headers(), raw);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private void storeCookies(List<String> setCookieHeaders) {
        for (String header : setCookieHeaders) {
            String[] parts = header.split(";");
            String[] nameValue = parts[0].split("=", 2);
            String name = nameValue[0].strip();
            String value = nameValue.length > 1 ? nameValue[1].strip() : "";
            boolean expired = value.isEmpty();
            for (int i = 1; i < parts.length; i++) {
                String attribute = parts[i].strip().toLowerCase();
                if (attribute.equals("max-age=0")) {
                    expired = true;
                }
            }
            if (expired) {
                cookies.remove(name);
            } else {
                cookies.put(name, value);
            }
        }
    }
}
