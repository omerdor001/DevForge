package com.devforge;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.devforge.support.AiOutputs;
import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.IntegrationTest;

import jakarta.persistence.EntityManagerFactory;
import tools.jackson.databind.JsonNode;

/**
 * N+1 audit: list endpoints must issue the same number of SQL statements whether they return two
 * items or eight. Counts come from Hibernate statistics (enabled in the test profile).
 */
class QueryCountIT extends IntegrationTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void setUp() {
        OPENAI.reset();
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }

    private static List<String> search(ApiClient client) {
        OPENAI.completes(AiOutputs.valid());
        String id = client.post("/api/v1/discovery/search", ApiClient.json("query", "A CI tool"))
                .body().path("id").asString();
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            JsonNode body = client.get("/api/v1/discovery/requests/" + id).body();
            if (body.path("status").asString().equals("SUCCEEDED")) {
                return body.path("ideas").valueStream().map(i -> i.path("id").asString()).toList();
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

    /** SQL statements executed while serving one GET request. */
    private long statements(ApiClient client, String path) {
        statistics.clear();
        Response response = client.get(path);
        assertThat(response.status()).as(path + ": " + response.rawBody()).isEqualTo(200);
        return statistics.getPrepareStatementCount();
    }

    @Test
    void listEndpointsDoNotIssueAQueryPerItem() {
        ApiClient small = registeredClient();
        List<String> smallIdeas = search(small).subList(0, 2);
        smallIdeas.forEach(id -> small.put("/api/v1/saved-projects/" + id, null));

        ApiClient large = registeredClient();
        List<String> largeIdeas = new java.util.ArrayList<>(search(large));
        largeIdeas.addAll(search(large));
        largeIdeas.forEach(id -> large.put("/api/v1/saved-projects/" + id, null));

        for (String path : List.of("/api/v1/saved-projects", "/api/v1/ideas", "/api/v1/discovery/requests")) {
            long few = statements(small, path);
            long many = statements(large, path);
            assertThat(many).as("%s: %d statements for 2 items, %d for 8", path, few, many).isEqualTo(few);
        }
    }
}
