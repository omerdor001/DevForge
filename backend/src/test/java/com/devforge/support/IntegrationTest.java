package com.devforge.support;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base class for full-stack integration tests: real HTTP server on a random port, real
 * PostgreSQL (Testcontainers, shared across test classes through the context cache).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
public abstract class IntegrationTest {

    public static final String PASSWORD = "correct-horse-battery";

    /** Shared fake OpenAI endpoint; one instance keeps the Spring context cacheable across classes. */
    protected static final FakeOpenAi OPENAI = new FakeOpenAi();

    /** Shared fake GitHub API for the roadmap export. */
    protected static final FakeGitHub GITHUB = new FakeGitHub();

    @DynamicPropertySource
    static void aiProperties(DynamicPropertyRegistry registry) {
        registry.add("devforge.ai.openai.base-url", OPENAI::baseUrl);
        registry.add("devforge.ai.openai.api-key", () -> "test-key");
        registry.add("devforge.github.api-url", GITHUB::baseUrl);
        registry.add("devforge.github.token", () -> "test-github-token");
    }

    @Value("${local.server.port}")
    private int port;

    protected ApiClient newClient() {
        return new ApiClient("http://localhost:" + port);
    }

    protected static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    /** A client with a freshly registered, logged-in user. */
    protected ApiClient registeredClient() {
        ApiClient client = newClient();
        client.fetchCsrf();
        ApiClient.Response response = client.post("/api/v1/auth/register",
                ApiClient.json("email", uniqueEmail(), "password", PASSWORD, "displayName", "Test User"));
        if (response.status() != 201) {
            throw new IllegalStateException("Registration failed: " + response);
        }
        return client;
    }
}
