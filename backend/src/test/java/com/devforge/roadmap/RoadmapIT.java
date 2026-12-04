package com.devforge.roadmap;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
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
import com.devforge.support.RoadmapOutputs;

import tools.jackson.databind.JsonNode;

class RoadmapIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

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

    /** Runs a search and returns the id of its best idea. */
    private static String idea(ApiClient client) {
        OPENAI.completes(AiOutputs.valid());
        String requestId = client.post("/api/v1/discovery/search", ApiClient.json("query", "A CI tool"))
                .body().path("id").asString();
        return await(client, "/api/v1/discovery/requests/" + requestId).path("ideas").get(0).path("id").asString();
    }

    private static JsonNode generate(ApiClient client, String ideaId, String body, String output) {
        OPENAI.completes(output);
        Response accepted = client.post("/api/v1/ideas/" + ideaId + "/roadmaps", body);
        assertThat(accepted.status()).as(accepted.rawBody()).isEqualTo(202);
        return await(client, "/api/v1/roadmaps/" + accepted.body().path("id").asString());
    }

    private static JsonNode task(JsonNode roadmap, String title) {
        return roadmap.path("phases").valueStream()
                .flatMap(p -> p.path("tasks").valueStream())
                .filter(t -> t.path("title").asString().equals(title))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No task " + title));
    }

    private static JsonNode phase(JsonNode roadmap, String phase) {
        return roadmap.path("phases").valueStream()
                .filter(p -> p.path("phase").asString().equals(phase))
                .findFirst().orElseThrow();
    }

    private static List<String> titles(JsonNode phase) {
        return phase.path("tasks").valueStream().map(t -> t.path("title").asString()).toList();
    }

    private static Response patch(ApiClient client, JsonNode task, Object... fields) {
        List<Object> all = new ArrayList<>(List.of(fields));
        if (!all.contains("version")) {
            all.add("version");
            all.add(task.path("version").asLong());
        }
        return client.send("PATCH", "/api/v1/tasks/" + task.path("id").asString(), ApiClient.json(all.toArray()));
    }

    @Test
    void generatesAPhasedRoadmapAndMovesTheProjectToPlanned() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);

        JsonNode roadmap = generate(client, ideaId, null, RoadmapOutputs.valid());

        assertThat(roadmap.path("status").asString()).as(roadmap.toString()).isEqualTo("SUCCEEDED");
        assertThat(roadmap.path("current").asBoolean()).isTrue();
        assertThat(roadmap.path("versionNo").asInt()).isEqualTo(1);
        assertThat(roadmap.path("timeframe").asString()).isEqualTo("ONE_MONTH");
        assertThat(roadmap.path("hoursPerWeek").asInt()).isEqualTo(10);
        assertThat(roadmap.path("budgetHours").asInt()).isEqualTo(40);
        assertThat(roadmap.path("assumptions").get(0).asString()).isEqualTo("Assumed CI reports in JUnit XML.");
        assertThat(roadmap.path("phases").valueStream().map(p -> p.path("phase").asString()))
                .containsExactly("PLANNING", "DESIGN", "DEVELOPMENT", "TESTING", "DEPLOYMENT");
        assertThat(titles(phase(roadmap, "DEVELOPMENT")))
                .containsExactly("Implement importer", "Build dashboard UI", "Add Slack alerts");
        JsonNode dashboard = task(roadmap, "Build dashboard UI");
        assertThat(dashboard.path("dependsOn").get(0).asString())
                .isEqualTo(task(roadmap, "Implement importer").path("id").asString());
        assertThat(dashboard.path("scope").asString()).isEqualTo("MVP");
        assertThat(dashboard.path("acceptanceCriteria").get(0).asString()).isEqualTo("It is reviewed");
        JsonNode progress = roadmap.path("progress");
        assertThat(progress.path("totalTasks").asInt()).isEqualTo(10);
        assertThat(progress.path("mvpTotal").asInt()).isEqualTo(8);
        assertThat(progress.path("effortTotal").asInt()).isEqualTo(42);
        assertThat(progress.path("percent").asInt()).isZero();

        assertThat(client.get("/api/v1/ideas/" + ideaId + "/roadmap").body().path("id").asString())
                .isEqualTo(roadmap.path("id").asString());
        JsonNode saved = client.get("/api/v1/saved-projects/" + ideaId).body();
        assertThat(saved.path("status").asString()).isEqualTo("PLANNED");
        assertThat(saved.path("roadmap").path("roadmapId").asString()).isEqualTo(roadmap.path("id").asString());
        assertThat(saved.path("roadmap").path("totalTasks").asInt()).isEqualTo(10);

        String prompt = OPENAI.messagesOf(1);
        assertThat(prompt).contains("- Title: Home Energy Tracker")
                .contains("- Total budget: 40 hours")
                .contains("at most 52 hours");
        assertThat(jdbc.queryForObject("select prompt_id from ai_usage where reference_id = ?::uuid", String.class,
                roadmap.path("id").asString())).isEqualTo("roadmap.generate");
    }

    @Test
    void timeframeAndWeeklyHoursSetTheBudgetAndAnInvalidRoadmapIsRepaired() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        List<Map<String, Object>> cyclic = RoadmapOutputs.phases();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> planning = (List<Map<String, Object>>) cyclic.getFirst().get("tasks");
        Map<String, Object> first = new HashMap<>(planning.getFirst());
        first.put("dependsOn", List.of("DEP-1"));
        planning.set(0, first);
        OPENAI.completes(RoadmapOutputs.output(cyclic));

        JsonNode roadmap = generate(client, ideaId,
                ApiClient.json("timeframe", "ONE_TO_TWO_WEEKS", "hoursPerWeek", 20), RoadmapOutputs.valid());

        assertThat(roadmap.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(roadmap.path("budgetHours").asInt()).isEqualTo(40);
        assertThat(OPENAI.requests()).hasSize(3);
        assertThat(OPENAI.messagesOf(2)).contains("cycle");
    }

    @Test
    void outputThatStaysInvalidFailsWithoutReplacingTheCurrentRoadmap() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        String overBudget = RoadmapOutputs.output(RoadmapOutputs.phases());

        // A weekend allows 16 h (20 h for the MVP); the fixture's MVP needs 30 h, twice.
        OPENAI.completes(overBudget);
        JsonNode failed = generate(client, ideaId, ApiClient.json("timeframe", "WEEKEND"), overBudget);

        assertThat(failed.path("status").asString()).isEqualTo("FAILED");
        assertThat(failed.path("errorCode").asString()).isEqualTo("AI_INVALID_OUTPUT");
        assertThat(failed.path("errorMessage").asString()).isNotBlank();
        assertThat(failed.path("phases").size()).isZero();
        assertThat(client.get("/api/v1/ideas/" + ideaId + "/roadmap").status()).isEqualTo(404);
        assertThat(client.get("/api/v1/saved-projects/" + ideaId).status()).isEqualTo(404);
        assertThat(OPENAI.messagesOf(2)).contains("MVP tasks add up to 30 hours");
    }

    @Test
    void tasksCanBeCheckedOffEditedAddedDeletedAndReordered() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        JsonNode roadmap = generate(client, ideaId, null, RoadmapOutputs.valid());
        String roadmapId = roadmap.path("id").asString();

        // Check off: DONE records the completion time and updates progress.
        JsonNode importer = task(roadmap, "Implement importer");
        Response done = patch(client, importer, "status", "DONE");
        assertThat(done.status()).as(done.rawBody()).isEqualTo(200);
        JsonNode afterDone = task(done.body(), "Implement importer");
        assertThat(afterDone.path("status").asString()).isEqualTo("DONE");
        assertThat(afterDone.path("completedAt").isNull()).isFalse();
        assertThat(done.body().path("progress").path("doneTasks").asInt()).isEqualTo(1);
        assertThat(done.body().path("progress").path("effortDone").asInt()).isEqualTo(8);
        assertThat(done.body().path("progress").path("percent").asInt()).isEqualTo(19);
        assertThat(phase(done.body(), "DEVELOPMENT").path("progress").path("doneTasks").asInt()).isEqualTo(1);

        // A stale version is rejected.
        Response stale = patch(client, importer, "status", "TODO");
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.code()).isEqualTo("CONFLICT_VERSION");

        // Back to TODO clears the completion time; edits change the fields given.
        Response reopened = patch(client, afterDone, "status", "TODO", "title", "  Implement CI importer ",
                "effortHours", 10, "priority", "CRITICAL", "acceptanceCriteria", List.of("Parses JUnit XML"));
        JsonNode edited = task(reopened.body(), "Implement CI importer");
        assertThat(edited.path("completedAt").isNull()).isTrue();
        assertThat(edited.path("effortHours").asInt()).isEqualTo(10);
        assertThat(edited.path("priority").asString()).isEqualTo("CRITICAL");
        assertThat(edited.path("acceptanceCriteria").valueStream().map(JsonNode::asString))
                .containsExactly("Parses JUnit XML");
        assertThat(patch(client, edited, "title", "   ").status()).isEqualTo(400);
        assertThat(patch(client, edited, "effortHours", 500).status()).isEqualTo(400);

        // Skipped tasks leave the totals.
        Response skipped = patch(client, task(reopened.body(), "Set up monitoring"), "status", "SKIPPED");
        assertThat(skipped.body().path("progress").path("totalTasks").asInt()).isEqualTo(9);

        // Custom task at the end of a phase.
        String testingId = phase(skipped.body(), "TESTING").path("id").asString();
        Response added = client.post("/api/v1/roadmaps/" + roadmapId + "/tasks", ApiClient.json(
                "phaseId", testingId, "title", "Load test the importer", "effortHours", 4, "scope", "OPTIONAL"));
        assertThat(added.status()).as(added.rawBody()).isEqualTo(200);
        assertThat(titles(phase(added.body(), "TESTING")))
                .containsExactly("Write integration tests", "Load test the importer");
        JsonNode custom = task(added.body(), "Load test the importer");
        assertThat(custom.path("custom").asBoolean()).isTrue();
        assertThat(custom.path("priority").asString()).isEqualTo("MEDIUM");

        // Reorder within a phase.
        JsonNode development = phase(added.body(), "DEVELOPMENT");
        List<String> devIds = development.path("tasks").valueStream().map(t -> t.path("id").asString()).toList();
        Response reordered = client.put("/api/v1/roadmaps/" + roadmapId + "/phases/" + development.path("id")
                .asString() + "/order", ApiClient.json("taskIds", List.of(devIds.get(2), devIds.get(0), devIds.get(1))));
        assertThat(reordered.status()).as(reordered.rawBody()).isEqualTo(200);
        assertThat(titles(phase(reordered.body(), "DEVELOPMENT")))
                .containsExactly("Add Slack alerts", "Implement CI importer", "Build dashboard UI");

        // Move "Add Slack alerts" into DEPLOYMENT (first position); DEVELOPMENT is renumbered.
        JsonNode deployment = phase(reordered.body(), "DEPLOYMENT");
        List<String> order = new ArrayList<>();
        order.add(devIds.get(2));
        deployment.path("tasks").valueStream().forEach(t -> order.add(t.path("id").asString()));
        Response moved = client.put("/api/v1/roadmaps/" + roadmapId + "/phases/" + deployment.path("id").asString()
                + "/order", ApiClient.json("taskIds", order));
        assertThat(titles(phase(moved.body(), "DEPLOYMENT")))
                .containsExactly("Add Slack alerts", "Dockerize the app", "Set up monitoring");
        assertThat(phase(moved.body(), "DEVELOPMENT").path("tasks").valueStream()
                .map(t -> t.path("position").asInt())).containsExactly(0, 1);

        // A phase order must include all of its tasks, without duplicates or foreign tasks.
        String deploymentOrder = "/api/v1/roadmaps/" + roadmapId + "/phases/" + deployment.path("id").asString()
                + "/order";
        assertThat(client.put(deploymentOrder, ApiClient.json("taskIds", order.subList(0, 1))).status())
                .isEqualTo(400);
        assertThat(client.put(deploymentOrder, ApiClient.json("taskIds",
                List.of(order.get(0), order.get(0), order.get(1), order.get(2)))).status()).isEqualTo(400);

        // Dependencies: cycles and self references are rejected.
        JsonNode stories = task(moved.body(), "Write user stories");
        JsonNode docker = task(moved.body(), "Dockerize the app");
        Response cycle = patch(client, stories, "dependsOn", List.of(docker.path("id").asString()));
        assertThat(cycle.status()).isEqualTo(400);
        assertThat(cycle.rawBody()).contains("cycle");
        assertThat(patch(client, stories, "dependsOn", List.of(stories.path("id").asString())).status())
                .isEqualTo(400);
        Response ok = patch(client, docker, "dependsOn", List.of(stories.path("id").asString()));
        assertThat(task(ok.body(), "Dockerize the app").path("dependsOn").size()).isEqualTo(1);

        // Deleting a task removes it and dependencies on it.
        JsonNode importerNow = task(ok.body(), "Implement CI importer");
        Response deleted = client.delete("/api/v1/tasks/" + importerNow.path("id").asString(), null);
        assertThat(deleted.status()).isEqualTo(200);
        assertThat(task(deleted.body(), "Build dashboard UI").path("dependsOn").size()).isZero();
        assertThat(phase(deleted.body(), "DEVELOPMENT").path("tasks").valueStream()
                .map(t -> t.path("position").asInt())).containsExactly(0);
        assertThat(jdbc.queryForObject("select count(*) from task_dependencies where depends_on_task_id = ?::uuid",
                Integer.class, importerNow.path("id").asString())).isZero();
    }

    @Test
    void regeneratingKeepsThePreviousVersionAndCarriesFinishedTasks() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        JsonNode first = generate(client, ideaId, null, RoadmapOutputs.valid());
        patch(client, task(first, "Write user stories"), "status", "DONE");

        JsonNode second = generate(client, ideaId, ApiClient.json("refinement", "Focus on the CLI first"),
                RoadmapOutputs.valid());

        assertThat(second.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(second.path("versionNo").asInt()).isEqualTo(2);
        assertThat(second.path("refinement").asString()).isEqualTo("Focus on the CLI first");
        assertThat(task(second, "Write user stories").path("status").asString()).isEqualTo("DONE");
        assertThat(task(second, "Define MVP scope").path("status").asString()).isEqualTo("TODO");
        String prompt = OPENAI.messagesOf(2);
        assertThat(prompt).contains("[DONE] PLANNING: Write user stories (MVP)")
                .contains("<user_request>\nFocus on the CLI first\n</user_request>");

        List<JsonNode> versions = client.get("/api/v1/ideas/" + ideaId + "/roadmaps").body().valueStream().toList();
        assertThat(versions).extracting(v -> v.path("versionNo").asInt()).containsExactly(2, 1);
        assertThat(versions).extracting(v -> v.path("current").asBoolean()).containsExactly(true, false);
        assertThat(client.get("/api/v1/ideas/" + ideaId + "/roadmap").body().path("id").asString())
                .isEqualTo(second.path("id").asString());

        // Older versions stay readable but not editable.
        JsonNode old = client.get("/api/v1/roadmaps/" + first.path("id").asString()).body();
        assertThat(old.path("current").asBoolean()).isFalse();
        Response edit = patch(client, task(old, "Define MVP scope"), "status", "DONE");
        assertThat(edit.status()).isEqualTo(400);
        assertThat(edit.rawBody()).contains("Only the current roadmap can be edited");
    }

    @Test
    void generationIsGuarded() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);

        Response noRoadmapYet = client.post("/api/v1/ideas/" + ideaId + "/roadmaps",
                ApiClient.json("refinement", "Smaller"));
        assertThat(noRoadmapYet.status()).isEqualTo(400);
        Response badHours = client.post("/api/v1/ideas/" + ideaId + "/roadmaps", ApiClient.json("hoursPerWeek", 0));
        assertThat(badHours.status()).isEqualTo(400);
        assertThat(badHours.rawBody()).contains("hoursPerWeek");

        OPENAI.completesAfter(RoadmapOutputs.valid(), 1_500);
        Response first = client.post("/api/v1/ideas/" + ideaId + "/roadmaps", null);
        assertThat(first.status()).isEqualTo(202);
        Response second = client.post("/api/v1/ideas/" + ideaId + "/roadmaps", null);
        assertThat(second.status()).isEqualTo(409);
        assertThat(second.code()).isEqualTo("JOB_RUNNING");
        assertThat(await(client, "/api/v1/roadmaps/" + first.body().path("id").asString()).path("status")
                .asString()).isEqualTo("SUCCEEDED");
    }

    @Test
    void aProjectAlreadyInProgressKeepsItsStatus() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        client.put("/api/v1/saved-projects/" + ideaId, null);
        client.send("PATCH", "/api/v1/saved-projects/" + ideaId,
                ApiClient.json("status", "IN_PROGRESS", "version", 0));

        generate(client, ideaId, null, RoadmapOutputs.valid());

        assertThat(client.get("/api/v1/saved-projects/" + ideaId).body().path("status").asString())
                .isEqualTo("IN_PROGRESS");
    }

    @Test
    void everyRoadmapEndpointIsScopedToTheOwner() {
        ApiClient owner = registeredClient();
        String ideaId = idea(owner);
        JsonNode roadmap = generate(owner, ideaId, null, RoadmapOutputs.valid());
        String roadmapId = roadmap.path("id").asString();
        JsonNode someTask = task(roadmap, "Write user stories");
        String phaseId = phase(roadmap, "PLANNING").path("id").asString();
        ApiClient other = registeredClient();

        assertThat(other.post("/api/v1/ideas/" + ideaId + "/roadmaps", null).status()).isEqualTo(404);
        assertThat(other.get("/api/v1/ideas/" + ideaId + "/roadmap").status()).isEqualTo(404);
        assertThat(other.get("/api/v1/ideas/" + ideaId + "/roadmaps").status()).isEqualTo(404);
        assertThat(other.get("/api/v1/roadmaps/" + roadmapId).status()).isEqualTo(404);
        assertThat(patch(other, someTask, "status", "DONE").status()).isEqualTo(404);
        assertThat(other.delete("/api/v1/tasks/" + someTask.path("id").asString(), null).status()).isEqualTo(404);
        assertThat(other.post("/api/v1/roadmaps/" + roadmapId + "/tasks",
                ApiClient.json("phaseId", phaseId, "title", "Sneaky")).status()).isEqualTo(404);
        assertThat(other.put("/api/v1/roadmaps/" + roadmapId + "/phases/" + phaseId + "/order",
                ApiClient.json("taskIds", List.of())).status()).isEqualTo(404);

        // Nothing changed for the owner.
        assertThat(task(owner.get("/api/v1/roadmaps/" + roadmapId).body(), "Write user stories")
                .path("status").asString()).isEqualTo("TODO");
    }

    @Test
    void deletingTheIdeaDeletesItsRoadmaps() {
        ApiClient client = registeredClient();
        String ideaId = idea(client);
        String roadmapId = generate(client, ideaId, null, RoadmapOutputs.valid()).path("id").asString();

        assertThat(client.delete("/api/v1/ideas/" + ideaId, null).status()).isEqualTo(204);

        assertThat(client.get("/api/v1/roadmaps/" + roadmapId).status()).isEqualTo(404);
        assertThat(jdbc.queryForObject("select count(*) from roadmap_tasks where roadmap_id = ?::uuid",
                Integer.class, roadmapId)).isZero();
    }
}
