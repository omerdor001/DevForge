package com.devforge.roadmap.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class TaskGraphTest {

    @Test
    void acyclicGraphsHaveNoCycle() {
        Map<String, Set<String>> edges = Map.of(
                "a", Set.of(), "b", Set.of("a"), "c", Set.of("a", "b"), "d", Set.of("c", "b"));
        assertThat(TaskGraph.findCycle(edges)).isEmpty();
    }

    @Test
    void findsAndClosesACycle() {
        Map<String, Set<String>> edges = Map.of("a", Set.of("b"), "b", Set.of("c"), "c", Set.of("a"), "d", Set.of());
        assertThat(TaskGraph.findCycle(edges)).hasValueSatisfying(cycle -> {
            assertThat(cycle).hasSize(4);
            assertThat(cycle.getFirst()).isEqualTo(cycle.getLast());
            assertThat(cycle).contains("a", "b", "c").doesNotContain("d");
        });
    }

    @Test
    void ignoresUnknownTargets() {
        assertThat(TaskGraph.findCycle(Map.of("a", Set.of("missing")))).isEmpty();
    }
}
