package com.devforge.discovery;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.devforge.support.AiOutputs;
import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.IntegrationTest;

import tools.jackson.databind.JsonNode;

class DiscoveryIT extends IntegrationTest {

    private static final String QUERY = "I want to build an advanced Java Spring Boot project involving AI agents.";

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetFake() {
        OPENAI.reset();
    }

    private static JsonNode awaitTerminal(ApiClient client, String requestId) {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            JsonNode body = client.get("/api/v1/discovery/requests/" + requestId).body();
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
        throw new AssertionError("Discovery request " + requestId + " did not finish in time");
    }

    private static String search(ApiClient client, String query, Map<String, Object> filters) {
        Response response = client.post("/api/v1/discovery/search", filters == null
                ? ApiClient.json("query", query)
                : ApiClient.json("query", query, "filters", filters));
        assertThat(response.status()).as(response.rawBody()).isEqualTo(202);
        return response.body().path("id").asString();
    }

    private static Map<String, Object> filters(String difficulty) {
        return new java.util.HashMap<>(Map.of("difficulty", difficulty, "technologies", List.of("Java"),
                "aiRequired", false, "externalApisRequired", false, "portfolioOriented", true,
                "realWorldProduct", false));
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    @Test
    void searchRunsAsAJobAndPersistsRankedIdeas() {
        ApiClient client = registeredClient();
        client.put("/api/v1/profile", ApiClient.json("experienceLevel", "ADVANCED", "interests", List.of("BACKEND"),
                "learningObjectives", List.of(), "orientations", List.of(), "technologies",
                List.of(Map.of("name", "Kotlin", "category", "LANGUAGE", "relation", "KNOWN"))));
        OPENAI.completes(AiOutputs.valid());

        Response accepted = client.post("/api/v1/discovery/search", ApiClient.json("query", QUERY));
        assertThat(accepted.status()).isEqualTo(202);
        assertThat(accepted.header("Location")).endsWith(accepted.body().path("id").asString());
        assertThat(accepted.body().path("status").asString()).isIn("PENDING", "RUNNING", "SUCCEEDED");

        JsonNode result = awaitTerminal(client, accepted.body().path("id").asString());
        assertThat(result.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(result.path("query").asString()).isEqualTo(QUERY);
        assertThat(result.path("interpretation").path("category").asString()).isEqualTo("Developer tooling");
        assertThat(result.path("assumptions").get(0).asString()).isEqualTo("Assumed a solo developer.");
        JsonNode ideas = result.path("ideas");
        assertThat(ideas.size()).isEqualTo(4);
        // Ordered by the model's relevanceRank and renumbered.
        assertThat(ideas.valueStream().map(i -> i.path("title").asString())).containsExactly(
                "Home Energy Tracker", "Release Notes Composer", "Flaky Test Detective", "Volunteer Shift Planner");
        assertThat(ideas.valueStream().map(i -> i.path("rank").asInt())).containsExactly(1, 2, 3, 4);
        assertThat(ideas.get(1).path("mainTechnologies").valueStream().map(JsonNode::asString))
                .containsExactly("Java", "Spring Boot", "PostgreSQL");

        // What was sent to the provider.
        JsonNode sent = OPENAI.requests().getFirst();
        assertThat(OPENAI.authorizations().getFirst()).isEqualTo("Bearer test-key");
        assertThat(sent.path("model").asString()).isEqualTo("gpt-5-mini");
        assertThat(sent.path("response_format").path("json_schema").path("strict").asBoolean()).isTrue();
        assertThat(sent.path("response_format").path("json_schema").path("schema").path("additionalProperties")
                .asBoolean(true)).isFalse();
        String prompt = OPENAI.messagesOf(0);
        assertThat(prompt).contains("<user_request>\n" + QUERY + "\n</user_request>")
                .contains("- Experience level: Advanced")
                .contains("- Uses today: Kotlin");

        // Usage is accounted with the reported model snapshot and a cost estimate.
        String requestId = result.path("id").asString();
        Map<String, Object> usage = jdbc.queryForMap(
                "select model, input_tokens, output_tokens, estimated_cost_usd, outcome, prompt_id "
                        + "from ai_usage where reference_id = ?::uuid", requestId);
        assertThat(usage).containsEntry("model", "gpt-5-mini-2025-08-07")
                .containsEntry("input_tokens", 1200).containsEntry("output_tokens", 3400)
                .containsEntry("outcome", "SUCCESS").containsEntry("prompt_id", "discovery.search");
        assertThat(((java.math.BigDecimal) usage.get("estimated_cost_usd")).doubleValue()).isPositive();
    }

    @Test
    void ideaDetailsContainEverySectionAndResolveTheStackToTheCatalog() {
        ApiClient client = registeredClient();
        OPENAI.completes(AiOutputs.valid());
        JsonNode result = awaitTerminal(client, search(client, QUERY, null));
        String ideaId = result.path("ideas").get(1).path("id").asString();

        Response detail = client.get("/api/v1/ideas/" + ideaId);

        assertThat(detail.status()).isEqualTo(200);
        JsonNode idea = detail.body();
        assertThat(idea.path("summary").path("title").asString()).isEqualTo("Release Notes Composer");
        assertThat(idea.path("discoveryRequestId").asString()).isEqualTo(result.path("id").asString());
        assertThat(idea.path("features").size()).isEqualTo(3);
        assertThat(idea.path("features").get(0).path("mvp").asBoolean()).isTrue();
        assertThat(idea.path("technologies").valueStream()
                .filter(t -> t.path("technology").path("name").asString().equals("PostgreSQL"))
                .findFirst().orElseThrow().path("technology").path("curated").asBoolean()).isTrue();
        JsonNode details = idea.path("details");
        for (String field : List.of("problemStatement", "targetAudience", "realWorldUseCase",
                "architectureOverview", "databaseRecommendations")) {
            assertThat(details.path(field).asString()).as(field).isNotBlank();
        }
        assertThat(details.path("integrations").get(0).path("name").asString()).isEqualTo("GitHub API");
        assertThat(details.path("alternatives").get(0).path("replaces").asString()).isEqualTo("PostgreSQL");
        assertThat(details.path("difficultyRationale").size()).isEqualTo(1);
    }

    @Test
    void malformedOutputIsRepairedOnce() {
        ApiClient client = registeredClient();
        OPENAI.completes("{ this is not json").completes(AiOutputs.valid());

        JsonNode result = awaitTerminal(client, search(client, QUERY, null));

        assertThat(result.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(OPENAI.requests()).hasSize(2);
        assertThat(OPENAI.messagesOf(1)).contains("did not pass validation").contains("not valid JSON");
        assertThat(count("select count(*) from ai_usage where reference_id = ?::uuid and outcome = 'INVALID_OUTPUT'",
                result.path("id").asString())).isEqualTo(1);
    }

    @Test
    void outputThatStaysInvalidFailsWithoutPersistingIdeas() {
        ApiClient client = registeredClient();
        List<Map<String, Object>> duplicates = AiOutputs.fourIdeas("ADVANCED", "ONE_MONTH");
        duplicates.set(1, AiOutputs.idea("Release Notes Composer", "Developer tooling", 1, "ADVANCED", "ONE_MONTH",
                List.of("Java", "Spring Boot", "PostgreSQL")));
        String invalid = AiOutputs.output(duplicates);
        OPENAI.completes(invalid).completes(invalid);

        JsonNode result = awaitTerminal(client, search(client, QUERY, null));

        assertThat(result.path("status").asString()).isEqualTo("FAILED");
        assertThat(result.path("errorCode").asString()).isEqualTo("AI_INVALID_OUTPUT");
        assertThat(result.path("errorMessage").asString()).contains("unusable answer");
        assertThat(result.path("ideas").isEmpty()).isTrue();
        assertThat(OPENAI.messagesOf(1)).contains("variations of the same concept");
        assertThat(count("select count(*) from project_ideas where discovery_request_id = ?::uuid",
                result.path("id").asString())).isZero();
    }

    @Test
    void explicitFiltersAreEnforced() {
        ApiClient client = registeredClient();
        OPENAI.completes(AiOutputs.output(AiOutputs.fourIdeas("ADVANCED", "ONE_MONTH")))
                .completes(AiOutputs.output(AiOutputs.fourIdeas("BEGINNER", "ONE_MONTH")));

        JsonNode result = awaitTerminal(client, search(client, "A small first project", filters("BEGINNER")));

        assertThat(result.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(result.path("filters").path("difficulty").asString()).isEqualTo("BEGINNER");
        assertThat(OPENAI.messagesOf(0)).contains("- Difficulty: Beginner").contains("- Technologies: Java")
                .contains("- Should be portfolio-oriented");
        assertThat(OPENAI.messagesOf(1)).contains("must have difficulty BEGINNER");
        assertThat(result.path("ideas").valueStream().map(i -> i.path("difficulty").asString()))
                .allMatch("BEGINNER"::equals);
    }

    @Test
    void transientProviderErrorsAreRetried() {
        ApiClient client = registeredClient();
        OPENAI.fails(429, Map.of("retry-after-ms", "5")).fails(503, Map.of()).completes(AiOutputs.valid());

        JsonNode result = awaitTerminal(client, search(client, QUERY, null));

        assertThat(result.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(OPENAI.requests()).hasSize(3);
    }

    @Test
    void persistentProviderErrorsFailTheJob() {
        ApiClient client = registeredClient();
        OPENAI.fails(500, Map.of()).fails(500, Map.of()).fails(500, Map.of());

        JsonNode result = awaitTerminal(client, search(client, QUERY, null));

        assertThat(result.path("status").asString()).isEqualTo("FAILED");
        assertThat(result.path("errorCode").asString()).isEqualTo("AI_PROVIDER_UNAVAILABLE");
        assertThat(OPENAI.requests()).hasSize(3);
    }

    @Test
    void refusalsAndTruncationFailWithSpecificCodes() {
        ApiClient client = registeredClient();
        OPENAI.refuses("I can't help with that.");
        assertThat(awaitTerminal(client, search(client, QUERY, null)).path("errorCode").asString())
                .isEqualTo("AI_REFUSED");

        OPENAI.truncates("{\"interpretation\":");
        assertThat(awaitTerminal(client, search(client, QUERY, null)).path("errorCode").asString())
                .isEqualTo("AI_INVALID_OUTPUT");
    }

    @Test
    void refinementKeepsTheOriginalRequestAndShowsPreviousIdeas() {
        ApiClient client = registeredClient();
        OPENAI.completes(AiOutputs.valid());
        String parentId = awaitTerminal(client, search(client, QUERY, null)).path("id").asString();
        OPENAI.completes(AiOutputs.valid());

        Response refined = client.post("/api/v1/discovery/requests/" + parentId + "/refine",
                ApiClient.json("instruction", "Use Java instead of Python."));
        assertThat(refined.status()).isEqualTo(202);
        JsonNode child = awaitTerminal(client, refined.body().path("id").asString());

        assertThat(child.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(child.path("parentId").asString()).isEqualTo(parentId);
        assertThat(child.path("query").asString()).isEqualTo(QUERY);
        assertThat(child.path("refinement").asString()).isEqualTo("Use Java instead of Python.");
        assertThat(OPENAI.messagesOf(1)).contains("Mode: refine previous results")
                .contains("- Home Energy Tracker: A practical tool")
                .contains("<user_request>\nUse Java instead of Python.\n</user_request>");
    }

    @Test
    void generatorPassesTheConfigurationAndEnforcesMustIncludes() {
        ApiClient client = registeredClient();
        List<Map<String, Object>> withoutAi = AiOutputs.fourIdeas("ADVANCED", "TWO_TO_THREE_MONTHS");
        withoutAi.forEach(i -> i.put("stack", List.of(Map.of("name", "Java", "role", "LANGUAGE", "reason", "x"),
                Map.of("name", "Spring Boot", "role", "BACKEND", "reason", "y"))));
        OPENAI.completes(AiOutputs.output(withoutAi))
                .completes(AiOutputs.output(AiOutputs.fourIdeas("ADVANCED", "TWO_TO_THREE_MONTHS")
                        .stream().peek(i -> i.put("stack", List.of(
                                Map.of("name", "Java", "role", "LANGUAGE", "reason", "x"),
                                Map.of("name", "OpenAI API", "role", "AI", "reason", "y"),
                                Map.of("name", "Distinct-" + i.get("title"), "role", "OTHER", "reason", "z"))))
                        .toList()));

        Map<String, Object> config = new java.util.HashMap<>();
        config.put("difficulty", "ADVANCED");
        config.put("duration", "TWO_TO_THREE_MONTHS");
        config.put("projectType", null);
        config.put("technologyPreference", "MIX");
        config.put("mustInclude", List.of("AI_CAPABILITIES", "TESTING_CICD"));
        config.put("freeText", "Something for open-source maintainers");
        Response accepted = client.post("/api/v1/discovery/generate", ApiClient.json(config.entrySet().stream()
                .flatMap(e -> java.util.stream.Stream.of(e.getKey(), e.getValue())).toArray()));
        assertThat(accepted.status()).as(accepted.rawBody()).isEqualTo(202);

        JsonNode result = awaitTerminal(client, accepted.body().path("id").asString());
        assertThat(result.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(result.path("mode").asString()).isEqualTo("GENERATE");
        assertThat(result.path("wizardConfig").path("technologyPreference").asString()).isEqualTo("MIX");
        assertThat(OPENAI.messagesOf(0)).contains("Mode: guided generator")
                .contains("- Difficulty: Advanced")
                .contains("- Project type: AI decides")
                .contains("- Must include: AI capabilities, Testing and CI/CD")
                .contains("Something for open-source maintainers");
        assertThat(OPENAI.messagesOf(1)).contains("must include AI capabilities");
    }

    @Test
    void surpriseMeNeedsNoInput() {
        ApiClient client = registeredClient();
        OPENAI.completes(AiOutputs.valid());

        Response accepted = client.post("/api/v1/discovery/surprise", null);
        JsonNode result = awaitTerminal(client, accepted.body().path("id").asString());

        assertThat(result.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(result.path("mode").asString()).isEqualTo("SURPRISE");
        assertThat(OPENAI.messagesOf(0)).contains("Mode: surprise me").contains("No profile provided");
    }

    @Test
    void requestsAndIdeasArePrivate() {
        ApiClient alice = registeredClient();
        OPENAI.completes(AiOutputs.valid());
        JsonNode result = awaitTerminal(alice, search(alice, QUERY, null));
        String requestId = result.path("id").asString();
        String ideaId = result.path("ideas").get(0).path("id").asString();

        ApiClient bob = registeredClient();
        assertThat(bob.get("/api/v1/discovery/requests/" + requestId).status()).isEqualTo(404);
        assertThat(bob.get("/api/v1/ideas/" + ideaId).status()).isEqualTo(404);
        assertThat(bob.post("/api/v1/discovery/requests/" + requestId + "/refine",
                ApiClient.json("instruction", "More advanced")).status()).isEqualTo(404);
        assertThat(newClient().get("/api/v1/ideas/" + ideaId).status()).isEqualTo(401);
    }

    @Test
    void invalidRequestsAreRejectedBeforeAnyAiCall() {
        ApiClient client = registeredClient();

        assertThat(client.post("/api/v1/discovery/search", ApiClient.json("query", "   ")).status()).isEqualTo(400);
        assertThat(client.post("/api/v1/discovery/search", ApiClient.json("query", "x".repeat(1001))).status())
                .isEqualTo(400);
        assertThat(client.post("/api/v1/discovery/search",
                ApiClient.json("query", "ok", "filters", Map.of("difficulty", "IMPOSSIBLE"))).status()).isEqualTo(400);
        assertThat(OPENAI.requests()).isEmpty();
    }

    @Test
    void concurrentJobsPerUserAreCapped() {
        ApiClient client = registeredClient();
        OPENAI.completesAfter(AiOutputs.valid(), 1500).completesAfter(AiOutputs.valid(), 1500);
        String first = search(client, QUERY, null);
        String second = search(client, QUERY, null);

        Response third = client.post("/api/v1/discovery/search", ApiClient.json("query", QUERY));

        assertThat(third.status()).isEqualTo(429);
        assertThat(third.code()).isEqualTo("TOO_MANY_JOBS");
        awaitTerminal(client, first);
        awaitTerminal(client, second);
    }

    @Test
    void optionsListEveryChoiceAndExampleQueries() {
        JsonNode options = registeredClient().get("/api/v1/discovery/options").body();

        assertThat(options.path("difficulties").size()).isEqualTo(4);
        assertThat(options.path("projectTypes").size()).isEqualTo(9);
        assertThat(options.path("technologyPreferences").size()).isEqualTo(4);
        assertThat(options.path("mustInclude").size()).isEqualTo(5);
        assertThat(options.path("exampleQueries").size()).isEqualTo(7);
    }
}
