package com.devforge.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.json.JsonMapper;

/** Model outputs for the exploration prompts, as the fake OpenAI server returns them. */
public final class ExploreOutputs {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    public static final List<String> COMPARE_CRITERIA = List.of("LEARNING_VALUE", "PORTFOLIO_VALUE",
            "ARCHITECTURE_COMPLEXITY", "IMPLEMENTATION_CHALLENGES", "SCALABILITY_POTENTIAL", "SCOPE");
    public static final List<String> STACK_CRITERIA = List.of("DEVELOPMENT_COMPLEXITY", "LEARNING_VALUE",
            "ECOSYSTEM", "PERFORMANCE", "SCALABILITY", "DEPLOYMENT", "PROJECT_FIT");

    private ExploreOutputs() {
    }

    private static List<Map<String, Object>> ratings(List<String> criteria, int score) {
        List<Map<String, Object>> ratings = new ArrayList<>();
        for (String criterion : criteria) {
            ratings.add(Map.of("criterion", criterion, "score", score, "rationale", "Because of " + criterion + "."));
        }
        return ratings;
    }

    public static Map<String, Object> assessment(String key, int score) {
        Map<String, Object> idea = new LinkedHashMap<>();
        idea.put("key", key);
        idea.put("ratings", ratings(COMPARE_CRITERIA, score));
        idea.put("strengths", List.of("Strong portfolio piece"));
        idea.put("weaknesses", List.of("Large scope"));
        return idea;
    }

    public static String comparison(List<Map<String, Object>> ideas, String recommended) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("ideas", ideas);
        output.put("recommendation", Map.of("key", recommended, "reasoning", "It matches your goal of learning AI.",
                "alternatives", "Pick B if you want something smaller."));
        output.put("caveats", List.of("Scores are estimates based on the descriptions."));
        return JSON.writeValueAsString(output);
    }

    public static String comparison(int ideaCount) {
        List<Map<String, Object>> ideas = new ArrayList<>();
        for (int i = 0; i < ideaCount; i++) {
            ideas.add(assessment(String.valueOf((char) ('A' + i)), 3 + (i % 2)));
        }
        return comparison(ideas, "A");
    }

    private static Map<String, Object> component(String key, String type) {
        return Map.of("key", key, "name", key + " component", "type", type, "responsibility", "Handles " + key + ".");
    }

    public static Map<String, Object> level(String level, int extraServices) {
        List<Map<String, Object>> components = new ArrayList<>(List.of(
                component("web", "CLIENT"), component("api", "SERVICE"), component("db", "DATABASE")));
        List<Map<String, Object>> connections = new ArrayList<>(List.of(
                Map.of("from", "web", "to", "api", "label", "REST"),
                Map.of("from", "api", "to", "db", "label", "SQL")));
        for (int i = 0; i < extraServices; i++) {
            components.add(component("svc" + i, i == 0 ? "QUEUE" : "WORKER"));
            connections.add(Map.of("from", "api", "to", "svc" + i, "label", "events"));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("level", level);
        out.put("title", level + " architecture");
        out.put("overview", "An overview of the " + level.toLowerCase() + " design.");
        out.put("components", components);
        out.put("connections", connections);
        out.put("technologies", List.of(Map.of("name", "PostgreSQL", "purpose", "Storage")));
        out.put("dataFlow", List.of("The client calls the API.", "The API stores data."));
        out.put("tradeoffs", List.of("Simple but limited."));
        out.put("complexity", extraServices == 0 ? "LOW" : extraServices < 3 ? "MEDIUM" : "HIGH");
        out.put("complexityNotes", "Grows with the number of components.");
        out.put("operations", List.of("One container."));
        out.put("whenAppropriate", "When the team is small.");
        return out;
    }

    public static String architecture(int juniorExtra, int midExtra, int seniorExtra) {
        return JSON.writeValueAsString(Map.of("levels", List.of(
                level("JUNIOR", juniorExtra), level("MID", midExtra), level("SENIOR", seniorExtra))));
    }

    public static String architecture() {
        return architecture(0, 1, 3);
    }

    public static Map<String, Object> stack(String key, List<String> technologies) {
        Map<String, Object> stack = new LinkedHashMap<>();
        stack.put("key", key);
        stack.put("name", String.join(" + ", technologies));
        stack.put("technologies", technologies);
        stack.put("summary", "Build it with " + String.join(", ", technologies) + ".");
        stack.put("ratings", ratings(STACK_CRITERIA, 4));
        stack.put("fitForYou", "You already know part of it.");
        stack.put("pros", List.of("Mature ecosystem"));
        stack.put("cons", List.of("More boilerplate"));
        return stack;
    }

    public static String stacks(List<Map<String, Object>> stacks, String bestFit) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("stacks", stacks);
        output.put("verdict", "Each stack trades speed of development against learning value.");
        output.put("bestFitKey", bestFit);
        return JSON.writeValueAsString(output);
    }

    public static String stacks() {
        return stacks(List.of(
                stack("S1", List.of("Java", "Spring Boot", "PostgreSQL")),
                stack("S2", List.of("Python", "FastAPI", "PostgreSQL"))), "S1");
    }
}
