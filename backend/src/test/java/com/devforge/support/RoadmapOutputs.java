package com.devforge.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import tools.jackson.databind.json.JsonMapper;

/** Model outputs for the roadmap prompt, as the fake OpenAI server returns them. */
public final class RoadmapOutputs {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private RoadmapOutputs() {
    }

    public static Map<String, Object> task(String key, String title, int hours, String scope, List<String> dependsOn) {
        Map<String, Object> task = new LinkedHashMap<>();
        task.put("key", key);
        task.put("title", title);
        task.put("description", "Do " + title.toLowerCase() + " for this project.");
        task.put("effortHours", hours);
        task.put("priority", "HIGH");
        task.put("scope", scope);
        task.put("dependsOn", dependsOn);
        task.put("acceptanceCriteria", List.of("It is reviewed"));
        return task;
    }

    public static Map<String, Object> phase(String phase, List<Map<String, Object>> tasks) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("phase", phase);
        p.put("summary", "Goal of " + phase.toLowerCase() + ".");
        p.put("tasks", new ArrayList<>(tasks));
        return p;
    }

    /** Ten MVP-hours-friendly tasks across all phases (MVP total 30 h, optional 12 h). */
    public static List<Map<String, Object>> phases() {
        return new ArrayList<>(List.of(
                phase("PLANNING", List.of(
                        task("PLAN-1", "Write user stories", 3, "MVP", List.of()),
                        task("PLAN-2", "Define MVP scope", 2, "MVP", List.of("PLAN-1")))),
                phase("DESIGN", List.of(
                        task("DES-1", "Design database schema", 3, "MVP", List.of("PLAN-2")),
                        task("DES-2", "Specify REST API", 3, "MVP", List.of("DES-1")))),
                phase("DEVELOPMENT", List.of(
                        task("DEV-1", "Implement importer", 8, "MVP", List.of("DES-2")),
                        task("DEV-2", "Build dashboard UI", 6, "MVP", List.of("DEV-1")),
                        task("DEV-3", "Add Slack alerts", 6, "OPTIONAL", List.of("DEV-1")))),
                phase("TESTING", List.of(
                        task("TEST-1", "Write integration tests", 3, "MVP", List.of("DEV-1")))),
                phase("DEPLOYMENT", List.of(
                        task("DEP-1", "Dockerize the app", 2, "MVP", List.of("DEV-2")),
                        task("DEP-2", "Set up monitoring", 6, "OPTIONAL", List.of("DEP-1"))))));
    }

    public static String output(List<Map<String, Object>> phases) {
        return output(phases, o -> { });
    }

    public static String output(List<Map<String, Object>> phases, Consumer<Map<String, Object>> customize) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("summary", "Build the importer first, then the dashboard, then deploy.");
        output.put("assumptions", List.of("Assumed CI reports in JUnit XML."));
        output.put("phases", phases);
        customize.accept(output);
        return JSON.writeValueAsString(output);
    }

    public static String valid() {
        return output(phases());
    }
}
