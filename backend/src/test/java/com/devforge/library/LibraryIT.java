package com.devforge.library;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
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

class LibraryIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetFake() {
        OPENAI.reset();
    }

    /** Four ideas with different difficulties and stacks, ranked in this order. */
    private static String mixedIdeas() {
        return AiOutputs.output(new ArrayList<>(List.of(
                AiOutputs.idea("Release Notes Composer", "Developer tooling", 1, "ADVANCED", "ONE_MONTH",
                        List.of("Java", "Spring Boot", "PostgreSQL")),
                AiOutputs.idea("Home Energy Tracker", "Home automation", 2, "BEGINNER", "WEEKEND",
                        List.of("Python", "FastAPI", "SQLite")),
                AiOutputs.idea("Volunteer Shift Planner", "Nonprofit operations", 3, "INTERMEDIATE", "ONE_MONTH",
                        List.of("TypeScript", "NestJS", "PostgreSQL")),
                AiOutputs.idea("Flaky Test Detective", "Quality engineering", 4, "ADVANCED", "ONE_MONTH",
                        List.of("Go", "gRPC", "ClickHouse")))));
    }

    static JsonNode awaitTerminal(ApiClient client, String requestId) {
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

    /** Runs a search with the given fake output and returns the finished request. */
    private static JsonNode discover(ApiClient client, String output) {
        OPENAI.completes(output);
        Response accepted = client.post("/api/v1/discovery/search",
                ApiClient.json("query", "Practical backend projects for my portfolio"));
        assertThat(accepted.status()).as(accepted.rawBody()).isEqualTo(202);
        JsonNode result = awaitTerminal(client, accepted.body().path("id").asString());
        assertThat(result.path("status").asString()).isEqualTo("SUCCEEDED");
        return result;
    }

    private static List<String> ideaIds(JsonNode request) {
        return request.path("ideas").valueStream().map(i -> i.path("id").asString()).toList();
    }

    private static Response patch(ApiClient client, String ideaId, Object... fields) {
        return client.send("PATCH", "/api/v1/saved-projects/" + ideaId, ApiClient.json(fields));
    }

    private static List<String> titles(Response page) {
        assertThat(page.status()).as(page.rawBody()).isEqualTo(200);
        return page.body().path("items").valueStream()
                .map(i -> i.path("idea").path("title").asString())
                .toList();
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    @Test
    void savingIsIdempotentAndShowsOnIdeaSummaries() {
        ApiClient client = registeredClient();
        JsonNode request = discover(client, mixedIdeas());
        String ideaId = ideaIds(request).getFirst();

        Response first = client.put("/api/v1/saved-projects/" + ideaId, null);
        Response second = client.put("/api/v1/saved-projects/" + ideaId, null);

        assertThat(first.status()).as(first.rawBody()).isEqualTo(200);
        assertThat(first.body().path("status").asString()).isEqualTo("IDEA");
        assertThat(first.body().path("favorite").asBoolean()).isFalse();
        assertThat(first.body().path("idea").path("title").asString()).isEqualTo("Release Notes Composer");
        assertThat(second.status()).isEqualTo(200);
        assertThat(second.body().path("version").asLong()).isEqualTo(first.body().path("version").asLong());
        assertThat(count("select count(*) from saved_projects where idea_id = ?::uuid", ideaId)).isEqualTo(1);

        JsonNode refreshed = client.get("/api/v1/discovery/requests/" + request.path("id").asString()).body();
        assertThat(refreshed.path("ideas").get(0).path("saved").path("status").asString()).as(refreshed.toString()).isEqualTo("IDEA");
        assertThat(refreshed.path("ideas").get(1).path("saved").isNull()).isTrue();
        assertThat(client.get("/api/v1/ideas/" + ideaId).body().path("summary").path("saved").path("status")
                .asString()).isEqualTo("IDEA");

        assertThat(client.delete("/api/v1/saved-projects/" + ideaId, null).status()).isEqualTo(204);
        assertThat(client.delete("/api/v1/saved-projects/" + ideaId, null).status()).isEqualTo(204);
        assertThat(client.get("/api/v1/saved-projects/" + ideaId).status()).isEqualTo(404);
        // Unsaving keeps the idea itself.
        assertThat(client.get("/api/v1/ideas/" + ideaId).status()).isEqualTo(200);
    }

    @Test
    void patchUpdatesStatusFavoriteAndNotesWithOptimisticLocking() {
        ApiClient client = registeredClient();
        String ideaId = ideaIds(discover(client, mixedIdeas())).getFirst();
        long version = client.put("/api/v1/saved-projects/" + ideaId, null).body().path("version").asLong();

        Response updated = patch(client, ideaId, "status", "IN_PROGRESS", "favorite", true,
                "notes", "  Start with the parser.\n\nThen the UI.  ", "version", version);

        assertThat(updated.status()).as(updated.rawBody()).isEqualTo(200);
        assertThat(updated.body().path("status").asString()).isEqualTo("IN_PROGRESS");
        assertThat(updated.body().path("favorite").asBoolean()).isTrue();
        assertThat(updated.body().path("notes").asString()).isEqualTo("Start with the parser.\n\nThen the UI.");
        long next = updated.body().path("version").asLong();
        assertThat(next).isGreaterThan(version);

        // A stale version is rejected and nothing changes.
        Response stale = patch(client, ideaId, "status", "COMPLETED", "version", version);
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.code()).isEqualTo("CONFLICT_VERSION");
        assertThat(client.get("/api/v1/saved-projects/" + ideaId).body().path("status").asString())
                .isEqualTo("IN_PROGRESS");

        // Omitted fields stay; an empty notes string clears the notes.
        Response cleared = patch(client, ideaId, "notes", "", "version", next);
        assertThat(cleared.body().path("notes").isNull()).isTrue();
        assertThat(cleared.body().path("favorite").asBoolean()).isTrue();
        assertThat(cleared.body().path("status").asString()).isEqualTo("IN_PROGRESS");

        Response missingVersion = patch(client, ideaId, "favorite", false);
        assertThat(missingVersion.status()).isEqualTo(400);
        Response tooLong = patch(client, ideaId, "notes", "x".repeat(10_001), "version", next + 1);
        assertThat(tooLong.status()).isEqualTo(400);
        Response badStatus = patch(client, ideaId, "status", "SHIPPED", "version", next + 1);
        assertThat(badStatus.status()).isEqualTo(400);
    }

    @Test
    void listFiltersCombine() {
        ApiClient client = registeredClient();
        List<String> ids = ideaIds(discover(client, mixedIdeas()));
        for (String id : ids) {
            client.put("/api/v1/saved-projects/" + id, null);
        }
        // Composer: IN_PROGRESS + favorite. Tracker: favorite. Planner: COMPLETED. Detective: IDEA.
        patch(client, ids.get(0), "status", "IN_PROGRESS", "favorite", true, "version", 0);
        patch(client, ids.get(1), "favorite", true, "version", 0);
        patch(client, ids.get(2), "status", "COMPLETED", "version", 0);

        String base = "/api/v1/saved-projects?sort=TITLE";
        assertThat(titles(client.get(base))).containsExactly("Flaky Test Detective", "Home Energy Tracker",
                "Release Notes Composer", "Volunteer Shift Planner");
        assertThat(titles(client.get(base + "&status=IDEA"))).containsExactly("Flaky Test Detective",
                "Home Energy Tracker");
        assertThat(titles(client.get(base + "&status=IN_PROGRESS&status=COMPLETED")))
                .containsExactly("Release Notes Composer", "Volunteer Shift Planner");
        assertThat(titles(client.get(base + "&favorite=true"))).containsExactly("Home Energy Tracker",
                "Release Notes Composer");
        assertThat(titles(client.get(base + "&difficulty=ADVANCED"))).containsExactly("Flaky Test Detective",
                "Release Notes Composer");
        assertThat(titles(client.get(base + "&tech=postgresql"))).containsExactly("Release Notes Composer",
                "Volunteer Shift Planner");
        assertThat(titles(client.get(base + "&tech=Spring%20Boot"))).containsExactly("Release Notes Composer");
        assertThat(titles(client.get(base + "&tech=Unknown%20Tech"))).isEmpty();
        assertThat(titles(client.get(base + "&q=TRACKER"))).containsExactly("Home Energy Tracker");
        // The summary is searched too ("A practical tool: <title>.").
        assertThat(titles(client.get(base + "&q=practical%20tool"))).hasSize(4);
        assertThat(titles(client.get(base + "&q=100%25"))).isEmpty();
        assertThat(titles(client.get(base + "&favorite=true&difficulty=ADVANCED&tech=java&status=IN_PROGRESS")))
                .containsExactly("Release Notes Composer");
        assertThat(titles(client.get(base + "&favorite=false&difficulty=BEGINNER"))).isEmpty();

        Response paged = client.get(base + "&size=3&page=1");
        assertThat(titles(paged)).containsExactly("Volunteer Shift Planner");
        assertThat(paged.body().path("totalItems").asLong()).isEqualTo(4);
        assertThat(paged.body().path("totalPages").asInt()).isEqualTo(2);
        assertThat(paged.body().path("page").asInt()).isEqualTo(1);

        // Default sort: most recently updated first.
        assertThat(titles(client.get("/api/v1/saved-projects")).getFirst()).isEqualTo("Volunteer Shift Planner");
    }

    @Test
    void everyEndpointIsScopedToTheOwner() {
        ApiClient owner = registeredClient();
        JsonNode request = discover(owner, mixedIdeas());
        String ideaId = ideaIds(request).getFirst();
        owner.put("/api/v1/saved-projects/" + ideaId, null);
        ApiClient other = registeredClient();

        assertThat(other.put("/api/v1/saved-projects/" + ideaId, null).status()).isEqualTo(404);
        assertThat(other.get("/api/v1/saved-projects/" + ideaId).status()).isEqualTo(404);
        assertThat(patch(other, ideaId, "favorite", true, "version", 0).status()).isEqualTo(404);
        assertThat(other.delete("/api/v1/saved-projects/" + ideaId, null).status()).isEqualTo(404);
        assertThat(other.get("/api/v1/saved-projects").body().path("totalItems").asLong()).isZero();
        assertThat(other.get("/api/v1/ideas/" + ideaId).status()).isEqualTo(404);
        assertThat(other.delete("/api/v1/ideas/" + ideaId, null).status()).isEqualTo(404);
        assertThat(other.get("/api/v1/ideas").body().path("totalItems").asLong()).isZero();
        assertThat(other.get("/api/v1/discovery/requests").body().path("totalItems").asLong()).isZero();
        assertThat(other.delete("/api/v1/discovery/requests/" + request.path("id").asString(), null).status())
                .isEqualTo(404);
        assertThat(other.post("/api/v1/ideas/" + ideaId + "/variants", "{}").status()).isEqualTo(404);

        // Nothing of the owner's changed.
        assertThat(owner.get("/api/v1/saved-projects/" + ideaId).body().path("favorite").asBoolean()).isFalse();
        assertThat(owner.get("/api/v1/ideas/" + ideaId).status()).isEqualTo(200);
        assertThat(OPENAI.requests()).hasSize(1);
    }

    @Test
    void unauthenticatedRequestsAreRejected() {
        ApiClient anonymous = newClient();
        assertThat(anonymous.get("/api/v1/saved-projects").status()).isEqualTo(401);
        assertThat(anonymous.get("/api/v1/discovery/requests").status()).isEqualTo(401);
        assertThat(anonymous.get("/api/v1/ideas").status()).isEqualTo(401);
    }

    @Test
    void deletingAnIdeaRemovesItsLibraryEntry() {
        ApiClient client = registeredClient();
        String ideaId = ideaIds(discover(client, mixedIdeas())).getFirst();
        client.put("/api/v1/saved-projects/" + ideaId, null);

        assertThat(client.delete("/api/v1/ideas/" + ideaId, null).status()).isEqualTo(204);

        assertThat(client.get("/api/v1/ideas/" + ideaId).status()).isEqualTo(404);
        assertThat(count("select count(*) from saved_projects where idea_id = ?::uuid", ideaId)).isZero();
        assertThat(count("select count(*) from project_features where idea_id = ?::uuid", ideaId)).isZero();
        assertThat(client.delete("/api/v1/ideas/" + ideaId, null).status()).isEqualTo(404);
    }

    @Test
    void deletingAHistoryEntryKeepsSavedIdeasOnly() {
        ApiClient client = registeredClient();
        JsonNode request = discover(client, mixedIdeas());
        String requestId = request.path("id").asString();
        List<String> ids = ideaIds(request);
        client.put("/api/v1/saved-projects/" + ids.get(1), null);
        // A refinement of the request survives as its own history entry.
        OPENAI.completes(mixedIdeas());
        String childId = client.post("/api/v1/discovery/requests/" + requestId + "/refine",
                ApiClient.json("instruction", "Smaller scope")).body().path("id").asString();
        awaitTerminal(client, childId);

        assertThat(client.delete("/api/v1/discovery/requests/" + requestId, null).status()).isEqualTo(204);

        assertThat(client.get("/api/v1/discovery/requests/" + requestId).status()).isEqualTo(404);
        assertThat(client.get("/api/v1/ideas/" + ids.get(0)).status()).isEqualTo(404);
        Response kept = client.get("/api/v1/ideas/" + ids.get(1));
        assertThat(kept.status()).isEqualTo(200);
        assertThat(kept.body().path("discoveryRequestId").isNull()).isTrue();
        assertThat(client.get("/api/v1/saved-projects").body().path("totalItems").asLong()).isEqualTo(1);
        JsonNode child = client.get("/api/v1/discovery/requests/" + childId).body();
        assertThat(child.path("parentId").isNull()).isTrue();
        assertThat(child.path("ideas").size()).isEqualTo(4);
    }

    @Test
    void historyListsRequestsNewestFirstWithIdeaTitles() {
        ApiClient client = registeredClient();
        JsonNode search = discover(client, mixedIdeas());
        OPENAI.completes(AiOutputs.valid());
        String generateId = client.post("/api/v1/discovery/generate", ApiClient.json("mustInclude", List.of()))
                .body().path("id").asString();
        awaitTerminal(client, generateId);

        Response all = client.get("/api/v1/discovery/requests");
        assertThat(all.status()).isEqualTo(200);
        assertThat(all.body().path("totalItems").asLong()).isEqualTo(2);
        JsonNode newest = all.body().path("items").get(0);
        assertThat(newest.path("id").asString()).isEqualTo(generateId);
        assertThat(newest.path("mode").asString()).isEqualTo("GENERATE");
        JsonNode older = all.body().path("items").get(1);
        assertThat(older.path("query").asString()).isEqualTo("Practical backend projects for my portfolio");
        assertThat(older.path("ideaCount").asInt()).isEqualTo(4);
        assertThat(older.path("ideaTitles").valueStream().map(JsonNode::asString)).containsExactly(
                "Release Notes Composer", "Home Energy Tracker", "Volunteer Shift Planner", "Flaky Test Detective");

        Response searches = client.get("/api/v1/discovery/requests?mode=SEARCH");
        assertThat(searches.body().path("items").valueStream().map(i -> i.path("id").asString()))
                .containsExactly(search.path("id").asString());

        Response recent = client.get("/api/v1/ideas?recent=true&size=5");
        assertThat(recent.status()).isEqualTo(200);
        assertThat(recent.body().path("totalItems").asLong()).isEqualTo(8);
        List<Instant> created = recent.body().path("items").valueStream()
                .map(i -> Instant.parse(i.path("createdAt").asString()))
                .toList();
        assertThat(created).hasSize(5).isSortedAccordingTo(Comparator.reverseOrder());
    }

    @Test
    void variantsAreGeneratedFromTheIdeaAndLinkedToIt() {
        ApiClient client = registeredClient();
        String ideaId = ideaIds(discover(client, mixedIdeas())).getFirst();
        Map<String, Object> variant = AiOutputs.idea("Changelog Bot", "Developer tooling", 1, "ADVANCED",
                "ONE_MONTH", List.of("Kotlin", "Ktor", "PostgreSQL"));
        List<Map<String, Object>> variants = new ArrayList<>(List.of(variant,
                AiOutputs.idea("Release Radar CLI", "Command-line tools", 2, "INTERMEDIATE", "WEEKEND",
                        List.of("Rust", "Clap")),
                AiOutputs.idea("Semantic Version Advisor", "Code review", 3, "ADVANCED", "ONE_MONTH",
                        List.of("TypeScript", "Node.js", "SQLite"))));
        OPENAI.completes(AiOutputs.output(variants));

        Response accepted = client.post("/api/v1/ideas/" + ideaId + "/variants",
                ApiClient.json("instruction", "Make it a CLI"));

        assertThat(accepted.status()).as(accepted.rawBody()).isEqualTo(202);
        assertThat(accepted.body().path("mode").asString()).isEqualTo("VARIANT");
        assertThat(accepted.body().path("parentIdeaId").asString()).isEqualTo(ideaId);
        JsonNode result = awaitTerminal(client, accepted.body().path("id").asString());
        assertThat(result.path("status").asString()).as(result.toString()).isEqualTo("SUCCEEDED");
        assertThat(result.path("query").asString()).isEqualTo("Make it a CLI");
        assertThat(result.path("ideas").size()).isEqualTo(3);
        String variantId = result.path("ideas").get(0).path("id").asString();
        assertThat(client.get("/api/v1/ideas/" + variantId).body().path("parentIdeaId").asString())
                .isEqualTo(ideaId);

        String prompt = OPENAI.messagesOf(1);
        assertThat(prompt).contains("Mode: alternative versions")
                .contains("- Title: Release Notes Composer")
                .contains("<user_request>\nMake it a CLI\n</user_request>")
                .contains("Return 3 ideas.");
        assertThat(OPENAI.requests().get(1).toString()).doesNotContain("Home Energy Tracker");

        JsonNode history = client.get("/api/v1/discovery/requests?mode=VARIANT").body().path("items").get(0);
        assertThat(history.path("parentIdeaTitle").asString()).isEqualTo("Release Notes Composer");

        // The body is optional, and refining a variant run keeps the idea it varies.
        OPENAI.completes(AiOutputs.output(variants));
        Response refine = client.post("/api/v1/discovery/requests/" + result.path("id").asString() + "/refine",
                ApiClient.json("instruction", "Even smaller"));
        JsonNode refined = awaitTerminal(client, refine.body().path("id").asString());
        assertThat(refined.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(refined.path("parentIdeaId").asString()).isEqualTo(ideaId);
        assertThat(OPENAI.messagesOf(2)).contains("Mode: refine previous results")
                .contains("- Title: Release Notes Composer");
        OPENAI.completes(AiOutputs.output(variants));
        assertThat(client.send("POST", "/api/v1/ideas/" + ideaId + "/variants", null).status()).isEqualTo(202);
    }

    @Test
    void runningRequestsCannotBeDeleted() {
        ApiClient client = registeredClient();
        OPENAI.completesAfter(mixedIdeas(), 1_500);
        String requestId = client.post("/api/v1/discovery/search", ApiClient.json("query", "Slow one"))
                .body().path("id").asString();

        Response response = client.delete("/api/v1/discovery/requests/" + requestId, null);

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.code()).isEqualTo("JOB_RUNNING");
        assertThat(awaitTerminal(client, requestId).path("status").asString()).isEqualTo("SUCCEEDED");
    }

    @Test
    void statusOptionsAreListed() {
        ApiClient client = registeredClient();
        Response options = client.get("/api/v1/saved-projects/options");
        assertThat(options.status()).isEqualTo(200);
        Map<String, String> labels = new LinkedHashMap<>();
        options.body().path("statuses").valueStream()
                .forEach(o -> labels.put(o.path("value").asString(), o.path("label").asString()));
        assertThat(labels).containsExactly(Map.entry("IDEA", "Idea"), Map.entry("PLANNED", "Planned"),
                Map.entry("IN_PROGRESS", "In progress"), Map.entry("COMPLETED", "Completed"),
                Map.entry("ARCHIVED", "Archived"));
    }
}
