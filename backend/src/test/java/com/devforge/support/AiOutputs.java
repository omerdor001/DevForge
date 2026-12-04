package com.devforge.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import tools.jackson.databind.json.JsonMapper;

/** Builds discovery outputs (as the model would return them) for tests. */
public final class AiOutputs {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private AiOutputs() {
    }

    public static Map<String, Object> idea(String title, String category, int rank, String difficulty,
            String duration, List<String> stack) {
        Map<String, Object> idea = new LinkedHashMap<>();
        idea.put("title", title);
        idea.put("summary", "A practical tool: " + title + ".");
        idea.put("problemStatement", "Teams lose time because " + title.toLowerCase() + " does not exist yet.");
        idea.put("targetAudience", "Backend developers on small teams");
        idea.put("realWorldUseCase", "A developer uses it every morning to triage work.");
        idea.put("features", List.of(
                Map.of("title", "Core workflow", "description", "The main flow end to end.", "mvp", true),
                Map.of("title", "Authentication", "description", "Sign-in with sessions.", "mvp", true),
                Map.of("title", "Insights dashboard", "description", "Charts of usage over time.", "mvp", false)));
        List<Map<String, Object>> stackItems = new ArrayList<>();
        String[] roles = {"LANGUAGE", "BACKEND", "DATABASE", "INFRASTRUCTURE", "FRONTEND", "AI"};
        for (int i = 0; i < stack.size(); i++) {
            stackItems.add(Map.of("name", stack.get(i), "role", roles[Math.min(i, roles.length - 1)],
                    "reason", "Fits the problem well."));
        }
        idea.put("stack", stackItems);
        idea.put("alternatives", List.of(Map.of("name", "MySQL", "replaces", "PostgreSQL",
                "tradeoff", "Familiar but weaker JSON support.")));
        idea.put("architectureOverview", "A modular monolith with a REST API and a background worker.");
        idea.put("databaseRecommendations", "PostgreSQL with JSONB for flexible metadata.");
        idea.put("integrations", List.of(Map.of("name", "GitHub API", "purpose", "Import repositories.")));
        idea.put("estimatedDuration", duration);
        idea.put("estimatedHours", 60);
        idea.put("difficulty", difficulty);
        idea.put("difficultyRationale", List.of("Background jobs and external API integration."));
        idea.put("projectType", "DEVELOPER_TOOL");
        idea.put("category", category);
        idea.put("complexity", "MEDIUM");
        idea.put("learningOutcomes", List.of("Designing background jobs", "Integrating third-party APIs"));
        idea.put("challenges", List.of("Handling API rate limits"));
        idea.put("futureImprovements", List.of("Team workspaces"));
        idea.put("matchExplanation", "Matches the request for a practical backend project.");
        idea.put("relevanceRank", rank);
        return idea;
    }

    /** Four distinct, valid ideas (ranks deliberately out of order). */
    public static List<Map<String, Object>> fourIdeas(String difficulty, String duration) {
        return new ArrayList<>(List.of(
                idea("Release Notes Composer", "Developer tooling", 2, difficulty, duration,
                        List.of("Java", "Spring Boot", "PostgreSQL")),
                idea("Home Energy Tracker", "Home automation", 1, difficulty, duration,
                        List.of("Python", "FastAPI", "SQLite", "Docker")),
                idea("Volunteer Shift Planner", "Nonprofit operations", 4, difficulty, duration,
                        List.of("TypeScript", "NestJS", "PostgreSQL", "Redis")),
                idea("Flaky Test Detective", "Quality engineering", 3, difficulty, duration,
                        List.of("Go", "gRPC", "ClickHouse"))));
    }

    public static String output(List<Map<String, Object>> ideas) {
        return output(ideas, interpretation -> { });
    }

    public static String output(List<Map<String, Object>> ideas, Consumer<Map<String, Object>> customize) {
        Map<String, Object> interpretation = new LinkedHashMap<>();
        interpretation.put("category", "Developer tooling");
        interpretation.put("difficulty", "ADVANCED");
        interpretation.put("technologies", List.of("Java", "Spring Boot"));
        interpretation.put("duration", null);
        interpretation.put("learningObjectives", List.of("AI agents"));
        interpretation.put("projectType", null);
        interpretation.put("domain", "Software teams");
        interpretation.put("constraints", List.of());
        customize.accept(interpretation);
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("interpretation", interpretation);
        output.put("assumptions", List.of("Assumed a solo developer."));
        output.put("ideas", ideas);
        return JSON.writeValueAsString(output);
    }

    public static String valid() {
        return output(fourIdeas("ADVANCED", "ONE_MONTH"));
    }
}
