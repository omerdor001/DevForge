package com.devforge.roadmap;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devforge.support.AiOutputs;
import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.FakeGitHub;
import com.devforge.support.IntegrationTest;
import com.devforge.support.RoadmapOutputs;

import tools.jackson.databind.JsonNode;

/**
 * Milestone 9: calendar estimates and roadmap export. The roadmap is RoadmapOutputs.valid(): ten
 * tasks, 42 hours, at the default 10 hours a week.
 */
class RoadmapExportIT extends IntegrationTest {

    @BeforeEach
    void resetFakes() {
        OPENAI.reset();
        GITHUB.reset();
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

    /** A user with a searched idea and its generated roadmap. */
    private static JsonNode roadmap(ApiClient client) {
        OPENAI.completes(AiOutputs.valid());
        String requestId = client.post("/api/v1/discovery/search", ApiClient.json("query", "A CI tool"))
                .body().path("id").asString();
        String ideaId = await(client, "/api/v1/discovery/requests/" + requestId).path("ideas").get(0).path("id")
                .asString();
        OPENAI.completes(RoadmapOutputs.valid());
        Response accepted = client.post("/api/v1/ideas/" + ideaId + "/roadmaps", null);
        assertThat(accepted.status()).as(accepted.rawBody()).isEqualTo(202);
        return await(client, "/api/v1/roadmaps/" + accepted.body().path("id").asString());
    }

    private static JsonNode task(JsonNode roadmap, String title) {
        return roadmap.path("phases").valueStream().flatMap(p -> p.path("tasks").valueStream())
                .filter(t -> t.path("title").asString().equals(title)).findFirst()
                .orElseThrow(() -> new AssertionError("No task " + title));
    }

    private static JsonNode setStatus(ApiClient client, JsonNode roadmap, String title, String status) {
        JsonNode task = task(roadmap, title);
        Response response = client.send("PATCH", "/api/v1/tasks/" + task.path("id").asString(),
                ApiClient.json("status", status, "version", task.path("version").asLong()));
        assertThat(response.status()).as(response.rawBody()).isEqualTo(200);
        return response.body();
    }

    private static Response exportToGitHub(ApiClient client, JsonNode roadmap, String repository) {
        return client.post("/api/v1/roadmaps/" + roadmap.path("id").asString() + "/export/github",
                ApiClient.json("repository", repository));
    }

    private static List<String> titles(JsonNode issues) {
        return issues.valueStream().map(i -> i.path("title").asString()).toList();
    }

    @Test
    void scheduleEstimatesOpenTasksInRoadmapOrderFromToday() {
        ApiClient client = registeredClient();
        JsonNode roadmap = roadmap(client);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        JsonNode schedule = roadmap.path("schedule");
        assertThat(LocalDate.parse(schedule.path("startsOn").asString())).isEqualTo(today);
        assertThat(schedule.path("remainingHours").asInt()).isEqualTo(42);
        // 42 h at 10 h/week = 29.4 days, rounded up.
        assertThat(LocalDate.parse(schedule.path("finish").asString())).isEqualTo(today.plusDays(30));
        assertThat(schedule.path("tasks")).hasSize(10);
        // The first task (3 h) needs 2.1 days -> 3.
        assertThat(schedule.path("tasks").get(0).path("taskId").asString())
                .isEqualTo(task(roadmap, "Write user stories").path("id").asString());
        assertThat(LocalDate.parse(schedule.path("tasks").get(0).path("finish").asString()))
                .isEqualTo(today.plusDays(3));

        JsonNode afterDone = setStatus(client, roadmap, "Write user stories", "DONE");
        assertThat(afterDone.path("schedule").path("remainingHours").asInt()).isEqualTo(39);
        assertThat(afterDone.path("schedule").path("tasks")).hasSize(9);
        assertThat(LocalDate.parse(afterDone.path("schedule").path("finish").asString()))
                .isEqualTo(today.plusDays(28));
    }

    @Test
    void markdownExportIsADownloadableChecklist() {
        ApiClient client = registeredClient();
        JsonNode roadmap = setStatus(client, roadmap(client), "Write user stories", "DONE");
        String path = "/api/v1/roadmaps/" + roadmap.path("id").asString() + "/export/markdown";

        Response response = client.getAccepting(path, "text/markdown");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.header("Content-Type")).startsWith("text/markdown").contains("UTF-8");
        assertThat(response.header("Content-Disposition"))
                .isEqualTo("attachment; filename=\"home-energy-tracker-roadmap-v1.md\"");
        assertThat(response.rawBody())
                .startsWith("# Home Energy Tracker: roadmap\n")
                .contains("Estimated finish: **")
                .contains("## 1. Planning")
                .contains("- [x] **Write user stories** · 3 h · High · MVP")
                .contains("- [ ] **Define MVP scope** · 2 h · High · MVP")
                .contains("  - After: Write user stories")
                .contains("  - Done when:\n    - It is reviewed");

        ApiClient stranger = registeredClient();
        assertThat(stranger.getAccepting(path, "text/markdown, application/problem+json").status())
                .isEqualTo(404);
    }

    @Test
    void gitHubExportCreatesOneIssuePerOpenTaskAndOnlyNewOnesOnTheNextRun() {
        ApiClient client = registeredClient();
        JsonNode roadmap = roadmap(client);
        setStatus(client, roadmap, "Write user stories", "DONE");
        roadmap = setStatus(client, roadmap, "Set up monitoring", "SKIPPED");

        Response first = exportToGitHub(client, roadmap, "Octo-Org/Demo-Repo");

        assertThat(first.status()).as(first.rawBody()).isEqualTo(200);
        assertThat(first.body().path("repository").asString()).isEqualTo("octo-org/demo-repo");
        assertThat(first.body().path("skipped").asInt()).isEqualTo(2);
        assertThat(titles(first.body().path("created"))).containsExactly("Define MVP scope",
                "Design database schema", "Specify REST API", "Implement importer", "Build dashboard UI",
                "Add Slack alerts", "Write integration tests", "Dockerize the app");

        List<FakeGitHub.Request> requests = GITHUB.requests();
        assertThat(requests).hasSize(8).allSatisfy(r -> {
            assertThat(r.path()).isEqualTo("/repos/Octo-Org/Demo-Repo/issues");
            assertThat(r.authorization()).isEqualTo("Bearer test-github-token");
        });
        JsonNode schema = requests.get(1).body();
        assertThat(schema.path("title").asString()).isEqualTo("Design database schema");
        assertThat(schema.path("labels").valueStream().map(JsonNode::asString)).containsExactly("devforge", "design");
        int scopeIssue = first.body().path("created").get(0).path("number").asInt();
        assertThat(schema.path("body").asString())
                .contains("- [ ] It is reviewed")
                .contains("- Phase: Design")
                .contains("- After: #" + scopeIssue + " Define MVP scope")
                .contains("- Estimated finish: ");
        // A dependency that is done has no issue: it is named without a number.
        assertThat(requests.get(0).body().path("body").asString()).contains("- After: Write user stories\n");

        Response again = exportToGitHub(client, roadmap, "octo-org/demo-repo");
        assertThat(again.body().path("created")).isEmpty();
        assertThat(again.body().path("existing")).hasSize(8);
        assertThat(GITHUB.requests()).hasSize(8);

        String testingPhase = roadmap.path("phases").valueStream()
                .filter(p -> p.path("phase").asString().equals("TESTING")).findFirst().orElseThrow()
                .path("id").asString();
        client.post("/api/v1/roadmaps/" + roadmap.path("id").asString() + "/tasks",
                ApiClient.json("phaseId", testingPhase, "title", "Load test the importer"));
        Response third = exportToGitHub(client, roadmap, "octo-org/demo-repo");
        assertThat(titles(third.body().path("created"))).containsExactly("Load test the importer");

        // Another repository gets its own issues.
        Response otherRepo = exportToGitHub(client, roadmap, "octo-org/other");
        assertThat(otherRepo.body().path("created")).hasSize(9);
    }

    @Test
    void aFailurePartWayKeepsTheCreatedIssuesAndTheNextRunContinues() {
        ApiClient client = registeredClient();
        JsonNode roadmap = roadmap(client);
        GITHUB.failAfter(2, 403, "Resource not accessible by personal access token");

        Response failed = exportToGitHub(client, roadmap, "octo-org/demo");

        assertThat(failed.status()).isEqualTo(502);
        assertThat(failed.code()).isEqualTo("GITHUB_EXPORT_FAILED");
        assertThat(failed.body().path("detail").asString())
                .contains("\"Issues: write\"")
                .contains("Resource not accessible by personal access token")
                .contains("2 issue(s) were created before the error");

        GITHUB.reset();
        Response resumed = exportToGitHub(client, roadmap, "octo-org/demo");
        assertThat(resumed.body().path("existing")).hasSize(2);
        assertThat(resumed.body().path("created")).hasSize(8);
        assertThat(GITHUB.requests()).hasSize(8);
    }

    @Test
    void gitHubErrorsAndBadInputAreExplained() {
        ApiClient client = registeredClient();
        JsonNode roadmap = roadmap(client);

        GITHUB.failAfter(0, 404, "Not Found");
        Response missing = exportToGitHub(client, roadmap, "octo-org/nope");
        assertThat(missing.status()).isEqualTo(502);
        assertThat(missing.body().path("detail").asString())
                .isEqualTo("Repository octo-org/nope was not found, or the token cannot see it.");

        for (String bad : List.of("no-slash", "a/b/c", "../etc", "owner/ name", "-owner/name")) {
            Response invalid = exportToGitHub(client, roadmap, bad);
            assertThat(invalid.status()).as(bad).isEqualTo(400);
            assertThat(invalid.body().path("errors").get(0).path("field").asString()).isEqualTo("repository");
        }

        ApiClient stranger = registeredClient();
        assertThat(exportToGitHub(stranger, roadmap, "octo-org/demo").status()).isEqualTo(404);
        assertThat(client.get("/api/v1/roadmaps/options").body().path("githubExportEnabled").asBoolean()).isTrue();
    }
}
