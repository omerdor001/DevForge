package com.devforge.mentor;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.IntegrationTest;

/** Runs in its own context with a low mentor limit. */
@TestPropertySource(properties = "devforge.ai.limits.mentor-per-hour=2")
class MentorRateLimitIT extends IntegrationTest {

    @Test
    void questionsPerHourAreLimited() {
        OPENAI.reset();
        ApiClient client = registeredClient();
        String id = MentorIT.conversation(client, MentorIT.idea(client));

        assertThat(MentorIT.ask(client, id, "One", "A").status()).isEqualTo(200);
        assertThat(MentorIT.ask(client, id, "Two", "B").status()).isEqualTo(200);
        Response limited = client.post("/api/v1/mentor/conversations/" + id + "/messages",
                ApiClient.json("content", "Three"));

        assertThat(limited.status()).isEqualTo(429);
        assertThat(limited.code()).isEqualTo("RATE_LIMITED");
        assertThat(limited.header("Retry-After")).isNotBlank();
    }
}
