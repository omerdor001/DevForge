package com.devforge.mentor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devforge.support.AiOutputs;
import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.IntegrationTest;
import com.devforge.support.RoadmapOutputs;

import tools.jackson.databind.JsonNode;

class MentorIT extends IntegrationTest {

    @BeforeEach
    void resetFake() {
        OPENAI.reset();
    }

    static JsonNode await(ApiClient client, String path) {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            JsonNode body = client.get(path).body();
            String status = body.path("status").asString();
            if (status.equals("SUCCEEDED") || status.equals("FAILED")) {
                return body;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        throw new AssertionError(path + " did not finish in time");
    }

    /** Runs a search and returns the id of the best idea ("Home Energy Tracker"). */
    static String idea(ApiClient client) {
        OPENAI.completes(AiOutputs.valid());
        String requestId = client.post("/api/v1/discovery/search", ApiClient.json("query", "A CI tool"))
                .body().path("id").asString();
        return await(client, "/api/v1/discovery/requests/" + requestId).path("ideas").get(0).path("id").asString();
    }

    static String conversation(ApiClient client, String ideaId) {
        Response created = client.post("/api/v1/ideas/" + ideaId + "/mentor/conversations", null);
        assertThat(created.status()).as(created.rawBody()).isEqualTo(201);
        return created.body().path("id").asString();
    }

    static Response ask(ApiClient client, String conversationId, String content, String answer) {
        OPENAI.completes(answer);
        return client.post("/api/v1/mentor/conversations/" + conversationId + "/messages",
                ApiClient.json("content", content));
    }

    /** The messages array of the n-th request sent to the model. */
    private static List<JsonNode> sentMessages(int index) {
        return OPENAI.requests().get(index).path("messages").valueStream().toList();
    }

    @Test
    void conversationsKeepProjectContextAndHistory() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        String id = conversation(client, ideaId);

        Response first = ask(client, id, "  How should I structure the importer?  ",
                "Split it into a **parser** and a **writer**.\n\n```java\nclass Parser {}\n```");

        assertThat(first.status()).as(first.rawBody()).isEqualTo(200);
        assertThat(first.body().path("question").path("content").asString())
                .isEqualTo("How should I structure the importer?");
        assertThat(first.body().path("question").path("seq").asInt()).isEqualTo(1);
        assertThat(first.body().path("answer").path("role").asString()).isEqualTo("ASSISTANT");
        assertThat(first.body().path("answer").path("content").asString()).contains("```java");
        assertThat(first.body().path("conversation").path("title").asString())
                .isEqualTo("How should I structure the importer?");
        assertThat(first.body().path("conversation").path("messageCount").asInt()).isEqualTo(2);

        List<JsonNode> sent = sentMessages(1);
        assertThat(sent.get(0).path("role").asString()).isEqualTo("system");
        assertThat(sent.get(0).path("content").asString()).contains("Guide and explain");
        assertThat(sent.get(1).path("content").asString()).contains("Project: Home Energy Tracker")
                .contains("Chosen stack: Python (language)")
                .contains("Roadmap: none yet")
                .contains("Summary of the earlier conversation:\n(none yet)");
        assertThat(sent.getLast().path("role").asString()).isEqualTo("user");
        assertThat(OPENAI.requests().get(1).path("model").asString()).isEqualTo("gpt-5-mini");
        assertThat(OPENAI.requests().get(1).has("response_format")).isFalse();

        ask(client, id, "And the writer?", "Write in batches.");
        List<JsonNode> second = sentMessages(2);
        assertThat(second.stream().map(m -> m.path("role").asString() + ":" + m.path("content").asString()).toList())
                .containsSubsequence("user:How should I structure the importer?",
                        "assistant:Split it into a **parser** and a **writer**.\n\n```java\nclass Parser {}\n```",
                        "user:And the writer?");

        // Cursor pagination: newest page first, each page oldest first.
        JsonNode page = client.get("/api/v1/mentor/conversations/" + id + "/messages?size=3").body();
        assertThat(page.path("items").valueStream().map(m -> m.path("seq").asInt())).containsExactly(2, 3, 4);
        assertThat(page.path("hasMore").asBoolean()).isTrue();
        JsonNode older = client.get("/api/v1/mentor/conversations/" + id + "/messages?size=3&before=2").body();
        assertThat(older.path("items").valueStream().map(m -> m.path("seq").asInt())).containsExactly(1);
        assertThat(older.path("hasMore").asBoolean()).isFalse();

        List<JsonNode> list = client.get("/api/v1/ideas/" + ideaId + "/mentor/conversations").body().valueStream()
                .toList();
        assertThat(list).extracting(c -> c.path("id").asString()).containsExactly(id);
        assertThat(list.getFirst().path("messageCount").asInt()).isEqualTo(4);
    }

    @Test
    void answersReflectTheRoadmapAndTheTaskInFocus() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        OPENAI.completes(RoadmapOutputs.valid());
        String roadmapId = client.post("/api/v1/ideas/" + ideaId + "/roadmaps", null).body().path("id").asString();
        JsonNode roadmap = await(client, "/api/v1/roadmaps/" + roadmapId);
        JsonNode stories = roadmap.path("phases").get(0).path("tasks").get(0);
        JsonNode scope = roadmap.path("phases").get(0).path("tasks").get(1);
        client.send("PATCH", "/api/v1/tasks/" + stories.path("id").asString(),
                ApiClient.json("status", "DONE", "version", stories.path("version").asLong()));
        String id = conversation(client, ideaId);

        OPENAI.completes("1. List the user stories.\n2. Cut to the MVP.");
        Response answer = client.post("/api/v1/mentor/conversations/" + id + "/messages",
                ApiClient.json("content", "Break down this task.", "taskId", scope.path("id").asString()));

        assertThat(answer.status()).as(answer.rawBody()).isEqualTo(200);
        assertThat(answer.body().path("question").path("taskId").asString()).isEqualTo(scope.path("id").asString());
        String context = sentMessages(2).get(1).path("content").asString();
        assertThat(context).contains("Roadmap progress: 7% (1 of 10 tasks done; MVP 1 of 8).")
                .contains("Current phase: Planning.")
                .contains("[Done] Planning: Write user stories (MVP)")
                .contains("The developer is asking about this task:\n- Title: Define MVP scope");

        // A task from another roadmap cannot be referenced.
        Response foreign = client.post("/api/v1/mentor/conversations/" + id + "/messages",
                ApiClient.json("content", "Help", "taskId", "00000000-0000-0000-0000-000000000123"));
        assertThat(foreign.status()).isEqualTo(400);
        assertThat(foreign.rawBody()).contains("taskId");
    }

    @Test
    void olderTurnsAreFoldedIntoASummaryOnTheFastTier() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        String id = conversation(client, ideaId);
        String q = "q".repeat(7_990);
        ask(client, id, "FIRST " + q, "Answer one.");
        ask(client, id, "SECOND " + q, "Answer two.");
        ask(client, id, "THIRD " + q, "Answer three.");

        // History is now over the character budget: the oldest exchange is summarised first.
        OPENAI.completes("Decided to use PostgreSQL for the importer.");
        Response fourth = ask(client, id, "What next?", "Write the writer.");

        assertThat(fourth.status()).as(fourth.rawBody()).isEqualTo(200);
        JsonNode summarize = OPENAI.requests().get(4);
        assertThat(summarize.path("model").asString()).isEqualTo("gpt-5-nano");
        assertThat(OPENAI.messagesOf(4)).contains("Developer: FIRST").contains("Mentor: Answer one.")
                .doesNotContain("SECOND");
        String chat = OPENAI.messagesOf(5);
        assertThat(chat).contains("Summary of the earlier conversation:\nDecided to use PostgreSQL for the importer.")
                .doesNotContain("FIRST").contains("SECOND").contains("What next?");

        // The summary is reused: the next question needs no new summarisation.
        ask(client, id, "Thanks", "You're welcome.");
        assertThat(OPENAI.requests()).hasSize(7);
        assertThat(OPENAI.messagesOf(6)).contains("Decided to use PostgreSQL for the importer.");
    }

    @Test
    void invalidQuestionsAndFailedCallsStoreNothing() {
        ApiClient client = registeredClient();
        String id = conversation(client, idea(client));
        String messages = "/api/v1/mentor/conversations/" + id + "/messages";

        assertThat(client.post(messages, ApiClient.json("content", "   ")).status()).isEqualTo(400);
        assertThat(client.post(messages, ApiClient.json("content", "x".repeat(8_001))).status()).isEqualTo(400);

        OPENAI.fails(500, Map.of()).fails(500, Map.of()).fails(500, Map.of());
        Response failed = client.post(messages, ApiClient.json("content", "Hello?"));
        assertThat(failed.status()).isEqualTo(503);
        assertThat(failed.code()).isEqualTo("AI_PROVIDER_UNAVAILABLE");

        assertThat(client.get(messages).body().path("items").size()).isZero();
        assertThat(client.get("/api/v1/mentor/conversations/" + id).body().path("messageCount").asInt()).isZero();
    }

    @Test
    void conversationsAreScopedToTheOwnerAndDeletedWithTheIdea() {
        ApiClient owner = registeredClient();
        String ideaId = idea(owner);
        String id = conversation(owner, ideaId);
        ask(owner, id, "Hi", "Hello.");
        ApiClient other = registeredClient();
        int calls = OPENAI.requests().size();

        assertThat(other.post("/api/v1/ideas/" + ideaId + "/mentor/conversations", null).status()).isEqualTo(404);
        assertThat(other.get("/api/v1/ideas/" + ideaId + "/mentor/conversations").status()).isEqualTo(404);
        assertThat(other.get("/api/v1/mentor/conversations/" + id).status()).isEqualTo(404);
        assertThat(other.get("/api/v1/mentor/conversations/" + id + "/messages").status()).isEqualTo(404);
        assertThat(other.post("/api/v1/mentor/conversations/" + id + "/messages", ApiClient.json("content", "Hi"))
                .status()).isEqualTo(404);
        assertThat(other.delete("/api/v1/mentor/conversations/" + id, null).status()).isEqualTo(404);
        assertThat(OPENAI.requests()).hasSize(calls);

        assertThat(owner.delete("/api/v1/ideas/" + ideaId, null).status()).isEqualTo(204);
        assertThat(owner.get("/api/v1/mentor/conversations/" + id).status()).isEqualTo(404);
    }

    @Test
    void conversationsCanBeDeleted() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        String id = conversation(client, ideaId);

        assertThat(client.delete("/api/v1/mentor/conversations/" + id, null).status()).isEqualTo(204);

        assertThat(client.get("/api/v1/mentor/conversations/" + id).status()).isEqualTo(404);
        assertThat(client.get("/api/v1/ideas/" + ideaId + "/mentor/conversations").body().size()).isZero();
    }
}
