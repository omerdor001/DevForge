package com.devforge.housekeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.devforge.support.AiOutputs;
import com.devforge.support.ApiClient;
import com.devforge.support.IntegrationTest;

import tools.jackson.databind.JsonNode;

class HousekeepingIT extends IntegrationTest {

    /** Long before anything the other tests create, so they are never affected. */
    private static final Instant CUTOFF = Instant.parse("2001-01-01T00:00:00Z");

    @Autowired
    private HousekeepingService housekeeping;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetFake() {
        OPENAI.reset();
    }

    private static JsonNode search(ApiClient client) {
        OPENAI.completes(AiOutputs.valid());
        String id = client.post("/api/v1/discovery/search", ApiClient.json("query", "A CI tool"))
                .body().path("id").asString();
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            JsonNode body = client.get("/api/v1/discovery/requests/" + id).body();
            if (body.path("status").asString().equals("SUCCEEDED")) {
                return body;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        throw new AssertionError("search did not finish");
    }

    private void backdate(String requestId) {
        jdbc.update("update project_ideas set created_at = '2000-01-01T00:00:00Z' where discovery_request_id = ?::uuid",
                requestId);
        jdbc.update("update discovery_requests set created_at = '2000-01-01T00:00:00Z' where id = ?::uuid", requestId);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    @Test
    void oldUnsavedIdeasAreRemovedButSavedAndUsedOnesStay() {
        ApiClient client = registeredClient();
        JsonNode request = search(client);
        String requestId = request.path("id").asString();
        List<String> ids = request.path("ideas").valueStream().map(i -> i.path("id").asString()).toList();
        client.put("/api/v1/saved-projects/" + ids.get(0), null);
        client.post("/api/v1/ideas/" + ids.get(1) + "/mentor/conversations", null);
        JsonNode recent = search(client);
        backdate(requestId);

        int deleted = housekeeping.purgeUnsavedIdeas(CUTOFF);

        assertThat(deleted).isEqualTo(2);
        assertThat(client.get("/api/v1/ideas/" + ids.get(0)).status()).isEqualTo(200);
        assertThat(client.get("/api/v1/ideas/" + ids.get(1)).status()).isEqualTo(200);
        assertThat(client.get("/api/v1/ideas/" + ids.get(2)).status()).isEqualTo(404);
        assertThat(client.get("/api/v1/ideas/" + ids.get(3)).status()).isEqualTo(404);
        // Recent ideas are untouched.
        assertThat(client.get("/api/v1/discovery/requests/" + recent.path("id").asString()).body()
                .path("ideas").size()).isEqualTo(4);
        // The old request still has ideas, so its history entry stays.
        assertThat(housekeeping.purgeEmptyRequests(CUTOFF)).isZero();
        assertThat(client.get("/api/v1/discovery/requests/" + requestId).status()).isEqualTo(200);
    }

    @Test
    void oldHistoryEntriesWithoutIdeasAreRemoved() {
        ApiClient client = registeredClient();
        String requestId = search(client).path("id").asString();
        backdate(requestId);

        assertThat(housekeeping.purgeUnsavedIdeas(CUTOFF)).isEqualTo(4);
        assertThat(housekeeping.purgeEmptyRequests(CUTOFF)).isEqualTo(1);

        assertThat(client.get("/api/v1/discovery/requests/" + requestId).status()).isEqualTo(404);
    }

    @Test
    void purgesDeleteEverythingAcrossSeveralBatches() {
        ApiClient client = registeredClient();
        String requestId = search(client).path("id").asString();
        backdate(requestId);

        // Four ideas in batches of three: one full batch, then a short one ends the loop.
        assertThat(housekeeping.purgeUnsavedIdeas(CUTOFF, 3)).isEqualTo(4);
        assertThat(housekeeping.purgeUnsavedIdeas(CUTOFF, 3)).isZero();
        assertThat(housekeeping.purgeEmptyRequests(CUTOFF, 1)).isEqualTo(1);
        assertThat(client.get("/api/v1/discovery/requests/" + requestId).status()).isEqualTo(404);
    }

    @Test
    void unusedCustomTechnologiesAreRemovedButCuratedAndUsedOnesStay() {
        ApiClient client = registeredClient();
        client.put("/api/v1/profile", ApiClient.json("experienceLevel", "ADVANCED", "interests", List.of(),
                "learningObjectives", List.of(), "orientations", List.of(), "technologies",
                List.of(Map.of("name", "Housekeeping Used Lang", "category", "LANGUAGE", "relation", "KNOWN"))));
        jdbc.update("insert into technologies (id, name, slug, category, curated) "
                + "values (gen_random_uuid(), 'Orphan Tool', 'orphan-tool-hk', 'TOOL', false)");
        int curated = count("select count(*) from technologies where curated");

        housekeeping.purgeUnusedTechnologies();

        assertThat(count("select count(*) from technologies where slug = 'orphan-tool-hk'")).isZero();
        assertThat(count("select count(*) from technologies where name = 'Housekeeping Used Lang'")).isEqualTo(1);
        assertThat(count("select count(*) from technologies where curated")).isEqualTo(curated);
    }

    @Test
    void retentionZeroSkipsTheIdeaPurge() {
        assertThat(housekeeping.run(null).ideas()).isZero();
    }
}
