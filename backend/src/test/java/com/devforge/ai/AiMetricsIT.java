package com.devforge.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.devforge.support.AiOutputs;
import com.devforge.support.ApiClient;
import com.devforge.support.IntegrationTest;

import io.micrometer.core.instrument.MeterRegistry;

class AiMetricsIT extends IntegrationTest {

    @Autowired
    private MeterRegistry meters;

    private double tokens(String direction) {
        var counter = meters.find("devforge.ai.tokens")
                .tags("operation", "discovery.search", "direction", direction)
                .counters();
        return counter.stream().mapToDouble(c -> c.count()).sum();
    }

    private long successfulCalls() {
        return meters.find("devforge.ai.calls").tags("operation", "discovery.search", "outcome", "SUCCESS")
                .timers().stream().mapToLong(t -> t.count()).sum();
    }

    @Test
    void everyAiCallIsMeasured() {
        OPENAI.reset();
        long callsBefore = successfulCalls();
        double inputBefore = tokens("input");
        double outputBefore = tokens("output");
        ApiClient client = registeredClient();
        OPENAI.completes(AiOutputs.valid());

        String id = client.post("/api/v1/discovery/search", ApiClient.json("query", "Metrics please"))
                .body().path("id").asString();
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline && successfulCalls() == callsBefore) {
            Thread.onSpinWait();
        }

        assertThat(successfulCalls()).isEqualTo(callsBefore + 1);
        assertThat(tokens("input") - inputBefore).isEqualTo(1200);
        assertThat(tokens("output") - outputBefore).isEqualTo(3400);
        assertThat(meters.find("devforge.ai.cost").tags("operation", "discovery.search").counter()).isNotNull();
        assertThat(id).isNotBlank();
    }
}
