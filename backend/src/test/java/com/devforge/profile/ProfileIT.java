package com.devforge.profile;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.devforge.profile.domain.Slugs;
import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.IntegrationTest;

import tools.jackson.databind.JsonNode;

class ProfileIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private static Map<String, String> tech(String name, String category, String relation) {
        return Map.of("name", name, "category", category, "relation", relation);
    }

    private static String profileJson(String experience, List<String> interests, List<Map<String, String>> techs) {
        return ApiClient.json(
                "experienceLevel", experience,
                "preferredDuration", "ONE_MONTH",
                "interests", interests,
                "learningObjectives", List.of("BUILD_PORTFOLIO", "EXPLORE_AI"),
                "orientations", List.of("PORTFOLIO"),
                "technologies", techs);
    }

    private static List<String> names(JsonNode technologies, String relation) {
        return technologies.valueStream()
                .filter(t -> t.path("relation").asString().equals(relation))
                .map(t -> t.path("technology").path("name").asString())
                .toList();
    }

    @Test
    void profileDoesNotExistUntilCreated() {
        ApiClient client = registeredClient();

        Response response = client.get("/api/v1/profile");

        assertThat(response.status()).isEqualTo(404);
        assertThat(response.code()).isEqualTo("NOT_FOUND");
        assertThat(client.get("/api/v1/me").body().path("onboardingCompleted").asBoolean()).isFalse();
    }

    @Test
    void savingAProfileRoundTripsAndCompletesOnboarding() {
        ApiClient client = registeredClient();
        String body = ApiClient.json(
                "experienceLevel", "PROFESSIONAL",
                "preferredDuration", "TWO_TO_THREE_MONTHS",
                "interests", List.of("AI_MACHINE_LEARNING", "BACKEND", "FULL_STACK", "DEVOPS", "CYBERSECURITY",
                        "AUTOMATION", "CLOUD_COMPUTING", "DISTRIBUTED_SYSTEMS", "DATA_ENGINEERING", "MOBILE",
                        "DEVELOPER_TOOLS"),
                "learningObjectives", List.of("LEARN_NEW_TECHNOLOGY", "ARCHITECTURE_AND_DESIGN",
                        "PRACTICE_BACKEND_OR_FRONTEND", "BUILD_PORTFOLIO", "EXPLORE_AI", "SOLVE_REAL_PROBLEMS",
                        "TESTING_AND_DEVOPS"),
                "orientations", List.of("PERSONAL_USE", "PORTFOLIO", "COMMERCIAL"),
                "technologies", List.of(
                        tech("Java", "LANGUAGE", "KNOWN"),
                        tech("spring boot", "FRAMEWORK", "KNOWN"),
                        tech("PostgreSQL", "DATABASE", "KNOWN"),
                        tech("Apache Kafka", "TOOL", "PRACTICE"),
                        tech("Rust", "LANGUAGE", "LEARN"),
                        tech("Java", "LANGUAGE", "PRACTICE")));

        Response saved = client.put("/api/v1/profile", body);
        assertThat(saved.status()).isEqualTo(200);

        Response loaded = client.get("/api/v1/profile");
        assertThat(loaded.status()).isEqualTo(200);
        JsonNode profile = loaded.body();
        assertThat(profile.path("experienceLevel").asString()).isEqualTo("PROFESSIONAL");
        assertThat(profile.path("preferredDuration").asString()).isEqualTo("TWO_TO_THREE_MONTHS");
        assertThat(profile.path("interests").size()).isEqualTo(11);
        assertThat(profile.path("learningObjectives").size()).isEqualTo(7);
        assertThat(profile.path("orientations").size()).isEqualTo(3);
        // "spring boot" resolves to the curated "Spring Boot"; Java appears under two relations.
        assertThat(names(profile.path("technologies"), "KNOWN"))
                .containsExactlyInAnyOrder("Java", "Spring Boot", "PostgreSQL");
        assertThat(names(profile.path("technologies"), "PRACTICE")).containsExactlyInAnyOrder("Apache Kafka", "Java");
        assertThat(names(profile.path("technologies"), "LEARN")).containsExactly("Rust");
        assertThat(client.get("/api/v1/me").body().path("onboardingCompleted").asBoolean()).isTrue();
    }

    @Test
    void putReplacesThePreviousProfile() {
        ApiClient client = registeredClient();
        client.put("/api/v1/profile", profileJson("BEGINNER", List.of("BACKEND", "DEVOPS"),
                List.of(tech("Java", "LANGUAGE", "KNOWN"), tech("Go", "LANGUAGE", "LEARN"))));

        Response replaced = client.put("/api/v1/profile", ApiClient.json(
                "experienceLevel", "INTERMEDIATE",
                "preferredDuration", null,
                "interests", List.of("MOBILE"),
                "learningObjectives", List.of(),
                "orientations", List.of(),
                "technologies", List.of(tech("Kotlin", "LANGUAGE", "KNOWN"))));

        assertThat(replaced.status()).isEqualTo(200);
        JsonNode profile = client.get("/api/v1/profile").body();
        assertThat(profile.path("experienceLevel").asString()).isEqualTo("INTERMEDIATE");
        assertThat(profile.path("preferredDuration").isNull()).isTrue();
        assertThat(profile.path("interests").valueStream().map(JsonNode::asString)).containsExactly("MOBILE");
        assertThat(profile.path("learningObjectives").isEmpty()).isTrue();
        assertThat(names(profile.path("technologies"), "KNOWN")).containsExactly("Kotlin");
        assertThat(names(profile.path("technologies"), "LEARN")).isEmpty();
    }

    @Test
    void customTechnologiesAreSharedBySlugButHiddenFromCatalogSearch() {
        ApiClient alice = registeredClient();
        ApiClient bob = registeredClient();

        alice.put("/api/v1/profile", profileJson("ADVANCED", List.of(),
                List.of(tech("Phoenix LiveView", "FRAMEWORK", "KNOWN"))));
        bob.put("/api/v1/profile", profileJson("ADVANCED", List.of(),
                List.of(tech("  phoenix   liveview ", "FRAMEWORK", "LEARN"))));

        JsonNode aliceTech = alice.get("/api/v1/profile").body().path("technologies").get(0).path("technology");
        JsonNode bobTech = bob.get("/api/v1/profile").body().path("technologies").get(0).path("technology");
        assertThat(aliceTech.path("curated").asBoolean()).isFalse();
        assertThat(bobTech.path("id").asString()).isEqualTo(aliceTech.path("id").asString());
        assertThat(bobTech.path("name").asString()).isEqualTo("Phoenix LiveView");

        Response search = bob.get("/api/v1/technologies?query=phoenix");
        assertThat(search.status()).isEqualTo(200);
        assertThat(search.body().isEmpty()).isTrue();
    }

    @Test
    void invalidProfilesAreRejectedWithFieldErrors() {
        ApiClient client = registeredClient();

        Response missingLevel = client.put("/api/v1/profile", ApiClient.json(
                "interests", List.of(), "learningObjectives", List.of(), "orientations", List.of(),
                "technologies", List.of()));
        assertThat(missingLevel.status()).isEqualTo(400);
        assertThat(missingLevel.body().path("errors").valueStream().map(e -> e.path("field").asString()))
                .contains("experienceLevel");

        Response unknownEnum = client.put("/api/v1/profile", profileJson("WIZARD", List.of(), List.of()));
        assertThat(unknownEnum.status()).isEqualTo(400);

        Response symbolsOnly = client.put("/api/v1/profile",
                profileJson("BEGINNER", List.of(), List.of(tech("!!!", "LANGUAGE", "KNOWN"))));
        assertThat(symbolsOnly.status()).isEqualTo(400);
        assertThat(symbolsOnly.body().path("errors").get(0).path("field").asString())
                .isEqualTo("technologies[0].name");

        List<Map<String, String>> tooMany = new ArrayList<>();
        for (int i = 0; i < 61; i++) {
            tooMany.add(tech("Tech " + i, "TOOL", "KNOWN"));
        }
        assertThat(client.put("/api/v1/profile", profileJson("BEGINNER", List.of(), tooMany)).status())
                .isEqualTo(400);

        assertThat(client.get("/api/v1/profile").status()).isEqualTo(404);
    }

    @Test
    void profilesArePrivateToTheirOwner() {
        ApiClient alice = registeredClient();
        ApiClient bob = registeredClient();
        alice.put("/api/v1/profile", profileJson("ADVANCED", List.of("BACKEND"), List.of()));

        assertThat(bob.get("/api/v1/profile").status()).isEqualTo(404);
        assertThat(newClient().get("/api/v1/profile").status()).isEqualTo(401);
    }

    @Test
    void skippingOnboardingCompletesItWithoutAProfile() {
        ApiClient client = registeredClient();

        assertThat(client.post("/api/v1/profile/skip-onboarding", null).status()).isEqualTo(204);

        assertThat(client.get("/api/v1/me").body().path("onboardingCompleted").asBoolean()).isTrue();
        assertThat(client.get("/api/v1/profile").status()).isEqualTo(404);
    }

    @Test
    void optionsExposeEveryEnumAndTheCuratedCatalog() {
        JsonNode options = registeredClient().get("/api/v1/profile/options").body();

        assertThat(options.path("experienceLevels").size()).isEqualTo(4);
        assertThat(options.path("experienceLevels").get(0).path("description").asString()).isNotBlank();
        assertThat(options.path("interests").size()).isEqualTo(11);
        assertThat(options.path("learningObjectives").size()).isEqualTo(7);
        assertThat(options.path("durations").size()).isEqualTo(5);
        assertThat(options.path("orientations").size()).isEqualTo(3);
        assertThat(options.path("technologyCategories").size()).isEqualTo(4);
        assertThat(options.path("suggestedTechnologies").size()).isGreaterThan(50);
        assertThat(options.path("suggestedTechnologies").valueStream())
                .allMatch(t -> t.path("curated").asBoolean());
    }

    @Test
    void seededSlugsMatchTheSlugAlgorithm() {
        List<Map<String, Object>> rows = jdbc.queryForList("select name, slug from technologies where curated");

        assertThat(rows).isNotEmpty().allSatisfy(row ->
                assertThat(Slugs.of((String) row.get("name"))).as("slug of %s", row.get("name"))
                        .isEqualTo(row.get("slug")));
    }

    @Test
    void catalogSearchRanksPrefixMatchesFirstAndFiltersByCategory() {
        ApiClient client = registeredClient();

        Response all = client.get("/api/v1/technologies?query=re");
        List<String> names = all.body().valueStream().map(t -> t.path("name").asString()).toList();
        assertThat(names).contains("React", "Redis", "PostgreSQL");
        assertThat(names.indexOf("React")).isLessThan(names.indexOf("PostgreSQL"));

        Response databases = client.get("/api/v1/technologies?query=re&category=DATABASE");
        assertThat(databases.body().valueStream().map(t -> t.path("category").asString()))
                .isNotEmpty().allMatch("DATABASE"::equals);

        // LIKE wildcards in user input are matched literally.
        assertThat(client.get("/api/v1/technologies?query=%25").body().isEmpty()).isTrue();
        assertThat(client.get("/api/v1/technologies?limit=3").body().size()).isEqualTo(3);
    }
}
