package com.devforge.common.github;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Minimal GitHub REST client: only what the roadmap export needs. The token is never logged. */
@Component
public class GitHubClient {

    public record Issue(int number, String url) {
    }

    /** A failed call. {@code status} is the HTTP status, or 0 when GitHub could not be reached. */
    public static class GitHubException extends RuntimeException {

        private final int status;

        public GitHubException(int status, String message) {
            super(message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }

    private final GitHubProperties properties;
    private final JsonMapper jsonMapper;
    private final RestClient restClient;

    public GitHubClient(GitHubProperties properties, JsonMapper jsonMapper) {
        this.properties = properties;
        this.jsonMapper = jsonMapper;
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(properties.apiUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader(HttpHeaders.USER_AGENT, "DevForge")
                .build();
    }

    public boolean configured() {
        return properties.configured();
    }

    /** Creates an issue in {@code owner/name}. Labels that do not exist yet are created by GitHub. */
    public Issue createIssue(String owner, String name, String title, String body, List<String> labels) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title);
        payload.put("body", body);
        payload.put("labels", labels);
        try {
            return restClient.post()
                    .uri("/repos/{owner}/{name}/issues", owner, name)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(jsonMapper.writeValueAsString(payload))
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        String text = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        if (status != 201) {
                            throw new GitHubException(status, message(text));
                        }
                        JsonNode json = jsonMapper.readTree(text);
                        return new Issue(json.path("number").asInt(), json.path("html_url").asString());
                    });
        } catch (ResourceAccessException e) {
            throw new GitHubException(0, "GitHub could not be reached (" + e.getClass().getSimpleName() + ")");
        }
    }

    /** GitHub's own error message, without echoing anything that came from us. */
    private String message(String body) {
        try {
            String message = jsonMapper.readTree(body).path("message").asString();
            return message.isBlank() ? "no message" : message;
        } catch (RuntimeException e) {
            return "no message";
        }
    }
}
