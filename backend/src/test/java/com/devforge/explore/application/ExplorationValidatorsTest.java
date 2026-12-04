package com.devforge.explore.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devforge.common.web.FieldValidationException;
import com.devforge.explore.application.ArchitectureOutput.Component;
import com.devforge.explore.application.ArchitectureOutput.Connection;
import com.devforge.explore.application.ArchitectureOutput.LevelOutput;
import com.devforge.explore.application.ArchitectureOutput.TechnologyChoice;
import com.devforge.explore.application.CompareOutput.CriterionScore;
import com.devforge.explore.application.CompareOutput.IdeaAssessment;
import com.devforge.explore.application.CompareOutput.Recommendation;
import com.devforge.explore.application.StackOutput.StackOption;
import com.devforge.explore.application.StackOutput.StackScore;
import com.devforge.explore.domain.ArchitectureLevel;
import com.devforge.explore.domain.CompareCriterion;
import com.devforge.explore.domain.ComplexityRating;
import com.devforge.explore.domain.ComponentType;
import com.devforge.explore.domain.StackCriterion;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ExplorationValidatorsTest {

    private static List<CriterionScore> allCompareScores() {
        return Arrays.stream(CompareCriterion.values()).map(c -> new CriterionScore(c, 3, "Because.")).toList();
    }

    private static IdeaAssessment assessment(String key, List<CriterionScore> scores) {
        return new IdeaAssessment(key, scores, List.of("s"), List.of("w"));
    }

    private static CompareOutput comparison(List<IdeaAssessment> ideas, String recommended) {
        return new CompareOutput(ideas, new Recommendation(recommended, "r", "a"), List.of());
    }

    @Test
    void comparisonAcceptsEveryIdeaWithEveryCriterion() {
        var output = comparison(List.of(assessment("A", allCompareScores()), assessment("b", allCompareScores())),
                "B");
        assertThat(ExplorationValidators.comparison(List.of("A", "B")).problems(output)).isEmpty();
    }

    @Test
    void comparisonReportsMissingUnknownAndDuplicateEntries() {
        List<CriterionScore> duplicated = new ArrayList<>(allCompareScores());
        duplicated.set(1, duplicated.getFirst());
        var output = comparison(List.of(assessment("A", duplicated), assessment("A", allCompareScores()),
                assessment("Z", allCompareScores())), "C");

        assertThat(ExplorationValidators.comparison(List.of("A", "B", "C")).problems(output))
                .anyMatch(p -> p.contains("rates LEARNING_VALUE more than once"))
                .anyMatch(p -> p.contains("missing ratings for [PORTFOLIO_VALUE]"))
                .anyMatch(p -> p.contains("Idea A is assessed more than once"))
                .anyMatch(p -> p.contains("'Z' is unknown"))
                .anyMatch(p -> p.contains("Idea B is missing"))
                .anyMatch(p -> p.contains("Idea C is missing"))
                .noneMatch(p -> p.contains("recommendation"));
    }

    @Test
    void comparisonRecommendationMustNameAComparedIdea() {
        var output = comparison(List.of(assessment("A", allCompareScores()), assessment("B", allCompareScores())),
                "C");
        assertThat(ExplorationValidators.comparison(List.of("A", "B")).problems(output))
                .containsExactly("The recommendation must name one of A, B.");
    }

    private static LevelOutput level(ArchitectureLevel level, int components, List<Connection> connections) {
        List<Component> nodes = new ArrayList<>();
        for (int i = 0; i < components; i++) {
            nodes.add(new Component("c" + i, "Component " + i, ComponentType.SERVICE, "Does things."));
        }
        return new LevelOutput(level, "t", "o", nodes, connections, List.of(new TechnologyChoice("Java", "p")),
                List.of("a", "b"), List.of("t"), ComplexityRating.LOW, "n", List.of("o"), "w");
    }

    private static final List<Connection> LINK = List.of(new Connection("c0", "C1", "calls"));

    @Test
    void architectureNeedsOrderedLevelsValidEdgesAndGrowth() {
        var valid = new ArchitectureOutput(List.of(level(ArchitectureLevel.JUNIOR, 2, LINK),
                level(ArchitectureLevel.MID, 3, LINK), level(ArchitectureLevel.SENIOR, 5, LINK)));
        assertThat(ExplorationValidators.architecture().problems(valid)).isEmpty();

        var flat = new ArchitectureOutput(List.of(level(ArchitectureLevel.JUNIOR, 3, LINK),
                level(ArchitectureLevel.MID, 3, LINK), level(ArchitectureLevel.SENIOR, 3, LINK)));
        assertThat(ExplorationValidators.architecture().problems(flat)).singleElement().asString()
                .contains("SENIOR level must have more components");

        var broken = new ArchitectureOutput(List.of(
                level(ArchitectureLevel.MID, 2, List.of(new Connection("c0", "nowhere", "x"))),
                level(ArchitectureLevel.JUNIOR, 2, List.of(new Connection("c1", "c1", "x"))),
                level(ArchitectureLevel.SENIOR, 5, LINK)));
        assertThat(ExplorationValidators.architecture().problems(broken))
                .anyMatch(p -> p.contains("JUNIOR, MID and SENIOR in that order"))
                .anyMatch(p -> p.contains("c0 -> nowhere must connect component keys"))
                .anyMatch(p -> p.contains("connects a component to itself"));
    }

    private static StackOption stack(String key, List<String> technologies) {
        List<StackScore> scores = Arrays.stream(StackCriterion.values()).map(c -> new StackScore(c, 4, "r")).toList();
        return new StackOption(key, "n", technologies, "s", scores, "f", List.of("p"), List.of("c"));
    }

    @Test
    void stacksMustMatchTheRequestedStacks() {
        var output = new StackOutput(List.of(stack("S1", List.of("Java", "Spring Boot", "PostgreSQL")),
                stack("S2", List.of("Python", "FastAPI"))), "v", "S2");
        List<List<String>> requested = List.of(List.of("java", "spring-boot"), List.of("Python", "Django"));

        assertThat(ExplorationValidators.stacks(requested).problems(output)).singleElement().asString()
                .contains("Stack S2 must include the requested technologies Django");
        assertThat(ExplorationValidators.stacks(List.of(List.of("Go"), List.of("Rust"), List.of("Java")))
                .problems(output)).anyMatch(p -> p.contains("Return exactly 3 stacks"));
        assertThat(ExplorationValidators.stacks(List.of()).problems(
                new StackOutput(output.stacks(), "v", "S9"))).containsExactly(
                        "bestFitKey must be one of the stack keys or null.");
        assertThat(ExplorationValidators.stacks(List.of()).problems(new StackOutput(output.stacks(), "v", null)))
                .isEmpty();
    }

    @Test
    void stackRequestsAreCleanedAndLimited() {
        assertThat(ExplorationService.cleanStacks(null)).isEmpty();
        assertThat(ExplorationService.cleanStacks(List.of(List.of(" Java ", "Java", ""), List.of("Go"))))
                .containsExactly(List.of("Java"), List.of("Go"));
        assertThatThrownBy(() -> ExplorationService.cleanStacks(List.of(List.of("Java"))))
                .isInstanceOf(FieldValidationException.class);
        assertThatThrownBy(() -> ExplorationService.cleanStacks(List.of(List.of("Java"), List.of(" "))))
                .isInstanceOf(FieldValidationException.class);
    }

    @Test
    void sanitizeCleansEveryStringInTheTree() {
        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode tree = mapper.readTree("{\"a\":\"  x\\u0007y \",\"b\":[\"\\u0000z\",{\"c\":\"" + "q".repeat(2500)
                + "\"}],\"n\":3}");

        JsonNode clean = ExplorationContent.sanitize(tree);

        assertThat(clean.path("a").asString()).isEqualTo("xy");
        assertThat(clean.path("b").get(0).asString()).isEqualTo("z");
        assertThat(clean.path("b").get(1).path("c").asString()).hasSize(ExplorationContent.MAX_TEXT);
        assertThat(clean.path("n").asInt()).isEqualTo(3);
    }
}
