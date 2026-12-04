package com.devforge.roadmap.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Dependency-graph checks shared by AI output validation and manual dependency edits. */
public final class TaskGraph {

    private TaskGraph() {
    }

    private enum Mark { VISITING, DONE }

    /**
     * Finds a dependency cycle. {@code edges} maps each task to the tasks it depends on; unknown
     * targets are ignored (they are reported separately as dangling dependencies).
     *
     * @return the tasks on one cycle, in dependency order and closed (first == last), if any
     */
    public static <K> Optional<List<K>> findCycle(Map<K, ? extends Set<K>> edges) {
        Map<K, Mark> marks = new HashMap<>();
        for (K start : edges.keySet()) {
            if (marks.containsKey(start)) {
                continue;
            }
            List<K> path = new ArrayList<>();
            Optional<List<K>> cycle = visit(start, edges, marks, path);
            if (cycle.isPresent()) {
                return cycle;
            }
        }
        return Optional.empty();
    }

    private static <K> Optional<List<K>> visit(K node, Map<K, ? extends Set<K>> edges, Map<K, Mark> marks,
            List<K> path) {
        marks.put(node, Mark.VISITING);
        path.add(node);
        Set<K> targets = edges.get(node);
        for (K next : targets == null ? Set.<K>of() : targets) {
            if (!edges.containsKey(next)) {
                continue;
            }
            Mark mark = marks.get(next);
            if (mark == Mark.VISITING) {
                List<K> cycle = new ArrayList<>(path.subList(path.indexOf(next), path.size()));
                cycle.add(next);
                return Optional.of(cycle);
            }
            if (mark == null) {
                Optional<List<K>> cycle = visit(next, edges, marks, path);
                if (cycle.isPresent()) {
                    return cycle;
                }
            }
        }
        path.removeLast();
        marks.put(node, Mark.DONE);
        return Optional.empty();
    }
}
