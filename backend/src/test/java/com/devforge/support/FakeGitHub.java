package com.devforge.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * In-process stand-in for GitHub's "create an issue" endpoint. Issues get increasing numbers;
 * {@link #failAfter} makes calls fail once a number of issues has been created.
 */
public final class FakeGitHub {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public record Request(String path, String authorization, JsonNode body) {
    }

    private final HttpServer server;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private final AtomicInteger nextNumber = new AtomicInteger(1);
    private volatile int successesLeft = Integer.MAX_VALUE;
    private volatile int failureStatus;
    private volatile String failureMessage = "";

    public FakeGitHub() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/repos/", this::handle);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void reset() {
        requests.clear();
        successesLeft = Integer.MAX_VALUE;
    }

    /** After {@code successes} more issues, answer every call with {@code status}. */
    public void failAfter(int successes, int status, String message) {
        successesLeft = successes;
        failureStatus = status;
        failureMessage = message;
    }

    public List<Request> requests() {
        return new ArrayList<>(requests);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String path = exchange.getRequestURI().getPath();
        requests.add(new Request(path, exchange.getRequestHeaders().getFirst("Authorization"), JSON.readTree(body)));
        int status;
        String response;
        if (!"POST".equals(exchange.getRequestMethod()) || !path.endsWith("/issues")) {
            status = 404;
            response = "{\"message\":\"Not Found\"}";
        } else if (successesLeft <= 0) {
            status = failureStatus;
            response = JSON.writeValueAsString(java.util.Map.of("message", failureMessage));
        } else {
            successesLeft--;
            int number = nextNumber.getAndIncrement();
            String repo = path.substring("/repos/".length(), path.length() - "/issues".length());
            status = 201;
            response = JSON.writeValueAsString(java.util.Map.of("number", number,
                    "html_url", "https://github.com/" + repo + "/issues/" + number));
        }
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
