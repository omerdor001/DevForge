package com.devforge;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import com.devforge.support.ApiClient.Response;
import com.devforge.support.IntegrationTest;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;

/**
 * Exports the OpenAPI document to {@code docs/openapi.json}. The frontend generates its API
 * types from that file, and CI fails if the committed copy differs from the exported one.
 */
class OpenApiExportIT extends IntegrationTest {

    private static final Path TARGET = Path.of("..", "docs", "openapi.json");

    @Test
    void exportsOpenApiDocument() throws IOException {
        Response response = newClient().get("/api/docs");
        assertThat(response.status()).isEqualTo(200);
        assertThat(response.body().path("paths").has("/api/v1/auth/login")).isTrue();

        JsonMapper pretty = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
        // Server URLs contain the random test port; drop them so the export is stable.
        ((tools.jackson.databind.node.ObjectNode) response.body()).remove("servers");
        Files.createDirectories(TARGET.getParent());
        Files.writeString(TARGET, pretty.writeValueAsString(response.body()) + "\n");
    }
}
