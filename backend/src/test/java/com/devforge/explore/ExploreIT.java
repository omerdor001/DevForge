package com.devforge.explore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devforge.support.AiOutputs;
import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.ExploreOutputs;
import com.devforge.support.IntegrationTest;

import tools.jackson.databind.JsonNode;

class ExploreIT extends IntegrationTest {

    @BeforeEach
    void resetFake() {
        OPENAI.reset();
    }

    private static JsonNode await(ApiClient client, String path) {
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

    /** Runs a search and returns the ids of its four ideas, best first. */
    private static List<String> ideas(ApiClient client) {
        OPENAI.completes(AiOutputs.valid());
        String requestId = client.post("/api/v1/discovery/search", ApiClient.json("query", "A CI tool"))
                .body().path("id").asString();
        return await(client, "/api/v1/discovery/requests/" + requestId).path("ideas").valueStream()
                .map(i -> i.path("id").asString())
                .toList();
    }

    private static JsonNode run(ApiClient client, String path, String body, String output) {
        OPENAI.completes(output);
        Response accepted = client.post(path, body);
        assertThat(accepted.status()).as(accepted.rawBody()).isEqualTo(202);
        assertThat(accepted.header("Location")).endsWith(accepted.body().path("id").asString());
        return await(client, "/api/v1/explorations/" + accepted.body().path("id").asString());
    }

    @Test
    void comparesIdeasWithARubricAndKeepsASnapshot() {
        ApiClient client = registeredClient();
        List<String> ids = ideas(client);

        JsonNode result = run(client, "/api/v1/explore/compare",
                ApiClient.json("ideaIds", List.of(ids.get(0), ids.get(1), ids.get(2))), ExploreOutputs.comparison(3));

        assertThat(result.path("status").asString()).as(result.toString()).isEqualTo("SUCCEEDED");
        assertThat(result.path("kind").asString()).isEqualTo("COMPARISON");
        JsonNode comparison = result.path("comparison");
        JsonNode first = comparison.path("ideas").get(0);
        assertThat(first.path("key").asString()).isEqualTo("A");
        assertThat(first.path("title").asString()).isEqualTo("Home Energy Tracker");
        assertThat(first.path("difficulty").asString()).isEqualTo("ADVANCED");
        assertThat(first.path("mainTechnologies").size()).isPositive();
        JsonNode assessment = comparison.path("assessment");
        assertThat(assessment.path("ideas").size()).isEqualTo(3);
        assertThat(assessment.path("ideas").get(0).path("ratings").size()).isEqualTo(6);
        assertThat(assessment.path("recommendation").path("key").asString()).isEqualTo("A");
        assertThat(result.path("ideas").valueStream().map(i -> i.path("title").asString()))
                .containsExactly("Home Energy Tracker", "Release Notes Composer", "Flaky Test Detective");

        String prompt = OPENAI.messagesOf(1);
        assertThat(prompt).contains("Idea A:\n- Title: Home Energy Tracker")
                .contains("Idea C:\n- Title: Flaky Test Detective")
                .contains("- LEARNING_VALUE: How much will building it grow")
                .doesNotContain("Volunteer Shift Planner");

        // History on every compared idea; the comparison survives deleting one of them.
        for (String id : ids.subList(0, 3)) {
            List<JsonNode> history = client.get("/api/v1/ideas/" + id + "/explorations").body().valueStream().toList();
            assertThat(history).extracting(h -> h.path("id").asString()).containsExactly(result.path("id").asString());
        }
        assertThat(client.get("/api/v1/ideas/" + ids.get(3) + "/explorations").body().size()).isZero();
        assertThat(client.delete("/api/v1/ideas/" + ids.get(1), null).status()).isEqualTo(204);
        JsonNode after = client.get("/api/v1/explorations/" + result.path("id").asString()).body();
        assertThat(after.path("ideas").size()).isEqualTo(2);
        assertThat(after.path("comparison").path("ideas").get(1).path("title").asString())
                .isEqualTo("Release Notes Composer");
    }

    @Test
    void comparisonRequestsAreValidatedAndOwnershipChecked() {
        ApiClient client = registeredClient();
        List<String> ids = ideas(client);
        ApiClient other = registeredClient();
        List<String> otherIds = ideas(other);
        int callsBefore = OPENAI.requests().size();

        assertThat(client.post("/api/v1/explore/compare", ApiClient.json("ideaIds", ids)).status())
                .isEqualTo(400);
        assertThat(client.post("/api/v1/explore/compare", ApiClient.json("ideaIds", ids.subList(0, 1))).status())
                .isEqualTo(400);
        assertThat(client.post("/api/v1/explore/compare",
                ApiClient.json("ideaIds", List.of(ids.get(0), ids.get(0)))).status()).isEqualTo(400);
        Response mixed = client.post("/api/v1/explore/compare",
                ApiClient.json("ideaIds", List.of(ids.get(0), otherIds.get(0))));
        assertThat(mixed.status()).isEqualTo(404);
        assertThat(OPENAI.requests()).hasSize(callsBefore);
    }

    @Test
    void architectureChallengeHasThreeLevelsAndIsRepairedWhenFlat() {
        ApiClient client = registeredClient();
        String ideaId = ideas(client).getFirst();
        OPENAI.completes(ExploreOutputs.architecture(2, 2, 2));

        JsonNode result = run(client, "/api/v1/ideas/" + ideaId + "/architecture-challenge", null,
                ExploreOutputs.architecture());

        assertThat(result.path("status").asString()).isEqualTo("SUCCEEDED");
        JsonNode levels = result.path("architecture").path("levels");
        assertThat(levels.valueStream().map(l -> l.path("level").asString()))
                .containsExactly("JUNIOR", "MID", "SENIOR");
        assertThat(levels.get(2).path("components").size()).isEqualTo(6);
        assertThat(levels.get(2).path("connections").get(2).path("to").asString()).isEqualTo("svc0");
        assertThat(OPENAI.messagesOf(2)).contains("SENIOR level must have more components");
        assertThat(OPENAI.messagesOf(1)).contains("- Title: Home Energy Tracker");
    }

    @Test
    void stackExperimentComparesRequestedStacksAndCanBeAdopted() {
        ApiClient client = registeredClient();
        String ideaId = ideas(client).getFirst();

        JsonNode result = run(client, "/api/v1/ideas/" + ideaId + "/stack-experiments",
                ApiClient.json("stacks", List.of(List.of("Java", "Spring Boot"), List.of("Python", "FastAPI"))),
                ExploreOutputs.stacks());

        assertThat(result.path("status").asString()).as(result.toString()).isEqualTo("SUCCEEDED");
        assertThat(result.path("requestedStacks").get(1).get(1).asString()).isEqualTo("FastAPI");
        JsonNode experiment = result.path("stackExperiment");
        assertThat(experiment.path("suggested").asBoolean()).isFalse();
        assertThat(experiment.path("result").path("stacks").size()).isEqualTo(2);
        assertThat(experiment.path("result").path("stacks").get(0).path("ratings").size()).isEqualTo(7);
        assertThat(experiment.path("result").path("bestFitKey").asString()).isEqualTo("S1");
        assertThat(OPENAI.messagesOf(1)).contains("- S1: Java, Spring Boot").contains("- S2: Python, FastAPI")
                .contains("- PROJECT_FIT:");

        OPENAI.completes(AiOutputs.valid());
        Response adopted = client.post("/api/v1/explorations/" + result.path("id").asString() + "/stacks/s2/adopt",
                null);
        assertThat(adopted.status()).as(adopted.rawBody()).isEqualTo(202);
        assertThat(adopted.body().path("mode").asString()).isEqualTo("VARIANT");
        assertThat(adopted.body().path("parentIdeaId").asString()).isEqualTo(ideaId);
        assertThat(adopted.body().path("query").asString()).contains("Python, FastAPI, PostgreSQL");
        await(client, "/api/v1/discovery/requests/" + adopted.body().path("id").asString());
        assertThat(client.post("/api/v1/explorations/" + result.path("id").asString() + "/stacks/S9/adopt", null)
                .status()).isEqualTo(404);
    }

    @Test
    void stackExperimentWithoutStacksAsksForSuggestionsAndRejectsBadInput() {
        ApiClient client = registeredClient();
        String ideaId = ideas(client).getFirst();

        JsonNode result = run(client, "/api/v1/ideas/" + ideaId + "/stack-experiments", null,
                ExploreOutputs.stacks());

        assertThat(result.path("stackExperiment").path("suggested").asBoolean()).isTrue();
        assertThat(OPENAI.messagesOf(1)).contains("None given. Choose three realistic stacks");

        List<List<String>> four = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            four.add(List.of("Tech" + i));
        }
        assertThat(client.post("/api/v1/ideas/" + ideaId + "/stack-experiments",
                ApiClient.json("stacks", four)).status()).isEqualTo(400);
        assertThat(client.post("/api/v1/ideas/" + ideaId + "/stack-experiments",
                ApiClient.json("stacks", List.of(List.of("Go")))).status()).isEqualTo(400);
    }

    @Test
    void outputThatStaysInvalidFails() {
        ApiClient client = registeredClient();
        List<String> ids = ideas(client);
        String wrong = ExploreOutputs.comparison(List.of(ExploreOutputs.assessment("A", 3)), "A");
        OPENAI.completes(wrong);

        JsonNode result = run(client, "/api/v1/explore/compare",
                ApiClient.json("ideaIds", ids.subList(0, 2)), wrong);

        assertThat(result.path("status").asString()).isEqualTo("FAILED");
        assertThat(result.path("errorCode").asString()).isEqualTo("AI_INVALID_OUTPUT");
        assertThat(result.path("comparison").isNull()).isTrue();
    }

    @Test
    void explorationsAreScopedToTheOwnerAndCanBeDeleted() {
        ApiClient owner = registeredClient();
        String ideaId = ideas(owner).getFirst();
        JsonNode result = run(owner, "/api/v1/ideas/" + ideaId + "/architecture-challenge", null,
                ExploreOutputs.architecture());
        String id = result.path("id").asString();
        ApiClient other = registeredClient();

        assertThat(other.get("/api/v1/explorations/" + id).status()).isEqualTo(404);
        assertThat(other.delete("/api/v1/explorations/" + id, null).status()).isEqualTo(404);
        assertThat(other.get("/api/v1/ideas/" + ideaId + "/explorations").status()).isEqualTo(404);
        assertThat(other.post("/api/v1/ideas/" + ideaId + "/architecture-challenge", null).status()).isEqualTo(404);
        assertThat(other.post("/api/v1/ideas/" + ideaId + "/stack-experiments", null).status()).isEqualTo(404);
        assertThat(other.post("/api/v1/explorations/" + id + "/stacks/S1/adopt", null).status()).isEqualTo(404);

        assertThat(owner.get("/api/v1/ideas/" + ideaId + "/explorations?kind=STACK_EXPERIMENT").body().size())
                .isZero();
        assertThat(owner.get("/api/v1/ideas/" + ideaId + "/explorations?kind=ARCHITECTURE_CHALLENGE").body().size())
                .isEqualTo(1);
        assertThat(owner.delete("/api/v1/explorations/" + id, null).status()).isEqualTo(204);
        assertThat(owner.get("/api/v1/explorations/" + id).status()).isEqualTo(404);
    }

    @Test
    void optionsDescribeTheRubrics() {
        JsonNode options = registeredClient().get("/api/v1/explore/options").body();
        assertThat(options.path("compareCriteria").size()).isEqualTo(6);
        assertThat(options.path("stackCriteria").size()).isEqualTo(7);
        JsonNode first = options.path("compareCriteria").get(0);
        assertThat(Map.of("value", first.path("value").asString(), "scoreOne", first.path("scoreOne").asString()))
                .containsEntry("value", "LEARNING_VALUE")
                .containsEntry("scoreOne", "Mostly repeats what the developer already knows");
    }
}
