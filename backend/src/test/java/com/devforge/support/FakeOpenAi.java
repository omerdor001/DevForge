package com.devforge.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * In-process stand-in for the OpenAI Chat Completions endpoint. Tests enqueue responses and
 * inspect the requests the application sent. Unqueued calls get HTTP 500.
 */
public final class FakeOpenAi {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpServer server;
    private final ConcurrentLinkedQueue<Reply> replies = new ConcurrentLinkedQueue<>();
    private final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    private final List<String> authorizations = new CopyOnWriteArrayList<>();

    public record Reply(int status, String body, long delayMillis, Map<String, String> headers) {
    }

    public FakeOpenAi() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/v1/chat/completions", this::handle);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    public void reset() {
        replies.clear();
        requests.clear();
        authorizations.clear();
    }

    /** A successful completion whose message content is {@code content}. */
    public FakeOpenAi completes(String content) {
        return completesAfter(content, 0);
    }

    public FakeOpenAi completesAfter(String content, long delayMillis) {
        replies.add(new Reply(200, completion(content, "stop", null), delayMillis, Map.of()));
        return this;
    }

    public FakeOpenAi refuses(String refusal) {
        replies.add(new Reply(200, completion(null, "stop", refusal), 0, Map.of()));
        return this;
    }

    public FakeOpenAi truncates(String partialContent) {
        replies.add(new Reply(200, completion(partialContent, "length", null), 0, Map.of()));
        return this;
    }

    public FakeOpenAi fails(int status, Map<String, String> headers) {
        replies.add(new Reply(status, "{\"error\":{\"type\":\"server_error\",\"code\":\"test\"}}", 0, headers));
        return this;
    }

    public List<JsonNode> requests() {
        return new ArrayList<>(requests);
    }

    public List<String> authorizations() {
        return new ArrayList<>(authorizations);
    }

    /** All message contents of the n-th request, joined. */
    public String messagesOf(int index) {
        StringBuilder text = new StringBuilder();
        requests.get(index).path("messages").forEach(m -> text.append(m.path("content").asString()).append('\n'));
        return text.toString();
    }

    private static String completion(String content, String finishReason, String refusal) {
        return JSON.writeValueAsString(Map.of(
                "id", "chatcmpl-test",
                "model", "gpt-5-mini-2025-08-07",
                "choices", List.of(Map.of(
                        "index", 0,
                        "finish_reason", finishReason,
                        "message", messageMap(content, refusal))),
                "usage", Map.of("prompt_tokens", 1200, "completion_tokens", 3400)));
    }

    private static Map<String, Object> messageMap(String content, String refusal) {
        Map<String, Object> message = new java.util.HashMap<>();
        message.put("role", "assistant");
        message.put("content", content);
        message.put("refusal", refusal);
        return message;
    }

    private void handle(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readAllBytes();
        requests.add(JSON.readTree(new String(body, StandardCharsets.UTF_8)));
        authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
        Reply reply = replies.poll();
        if (reply == null) {
            reply = new Reply(500, "{\"error\":{\"type\":\"no_reply_queued\"}}", 0, Map.of());
        }
        if (reply.delayMillis() > 0) {
            try {
                Thread.sleep(reply.delayMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        reply.headers().forEach((k, v) -> exchange.getResponseHeaders().add(k, v));
        exchange.sendResponseHeaders(reply.status(), bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
