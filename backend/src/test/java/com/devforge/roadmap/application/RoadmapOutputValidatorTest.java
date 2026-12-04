package com.devforge.roadmap.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.roadmap.application.RoadmapOutput.PhaseOutput;
import com.devforge.roadmap.application.RoadmapOutput.TaskOutput;
import com.devforge.roadmap.domain.RoadmapBudget;
import com.devforge.roadmap.domain.RoadmapPhaseType;
import com.devforge.roadmap.domain.TaskPriority;
import com.devforge.roadmap.domain.TaskScope;

class RoadmapOutputValidatorTest {

    private static TaskOutput task(String key, int hours, TaskScope scope, String... dependsOn) {
        return new TaskOutput(key, "Task " + key, "Description", hours, TaskPriority.HIGH, scope,
                List.of(dependsOn), List.of());
    }

    private static List<PhaseOutput> phases() {
        return new ArrayList<>(List.of(
                new PhaseOutput(RoadmapPhaseType.PLANNING, "s", List.of(task("P1", 4, TaskScope.MVP))),
                new PhaseOutput(RoadmapPhaseType.DESIGN, "s", List.of(task("D1", 4, TaskScope.MVP, "P1"))),
                new PhaseOutput(RoadmapPhaseType.DEVELOPMENT, "s", List.of(
                        task("V1", 10, TaskScope.MVP, "D1"),
                        task("V2", 20, TaskScope.OPTIONAL, "V1"))),
                new PhaseOutput(RoadmapPhaseType.TESTING, "s", List.of(task("T1", 4, TaskScope.MVP, "V1"))),
                new PhaseOutput(RoadmapPhaseType.DEPLOYMENT, "s", List.of(task("X1", 2, TaskScope.MVP, "t1")))));
    }

    private static List<String> problems(List<PhaseOutput> phases, int budget) {
        return new RoadmapOutputValidator(budget).problems(new RoadmapOutput("Summary", List.of(), phases));
    }

    @Test
    void acceptsAValidRoadmapWithCaseInsensitiveKeys() {
        assertThat(problems(phases(), 40)).isEmpty();
    }

    @Test
    void reportsMissingAndDuplicatePhases() {
        List<PhaseOutput> phases = phases();
        phases.set(4, new PhaseOutput(RoadmapPhaseType.TESTING, "s", List.of(task("X1", 1, TaskScope.MVP))));

        assertThat(problems(phases, 40)).anyMatch(p -> p.contains("Phase TESTING appears more than once"))
                .anyMatch(p -> p.contains("Phase DEPLOYMENT is missing"));
    }

    @Test
    void reportsDanglingSelfAndDuplicateKeys() {
        List<PhaseOutput> phases = phases();
        phases.set(0, new PhaseOutput(RoadmapPhaseType.PLANNING, "s", List.of(
                task("P1", 1, TaskScope.MVP, "NOPE"),
                task("P2", 1, TaskScope.MVP, "P2"),
                task("p1", 1, TaskScope.MVP))));

        assertThat(problems(phases, 40))
                .anyMatch(p -> p.contains("unknown key 'NOPE'"))
                .anyMatch(p -> p.contains("'P2' depends on itself"))
                .anyMatch(p -> p.contains("'p1' is used more than once"));
    }

    @Test
    void reportsDependencyCycles() {
        List<PhaseOutput> phases = phases();
        phases.set(0, new PhaseOutput(RoadmapPhaseType.PLANNING, "s", List.of(task("P1", 4, TaskScope.MVP, "X1"))));

        assertThat(problems(phases, 40)).singleElement().asString().contains("cycle").contains("P1");
    }

    @Test
    void mvpEffortMustFitTheBudgetWithTolerance() {
        // MVP = 24 h. Budget 18 h allows 23 h; budget 19 h allows 24 h.
        assertThat(problems(phases(), 18)).singleElement().asString()
                .contains("MVP tasks add up to 24 hours").contains("at most 23");
        assertThat(problems(phases(), 19)).isEmpty();
    }

    @Test
    void developmentNeedsAnMvpTask() {
        List<PhaseOutput> phases = phases();
        phases.set(2, new PhaseOutput(RoadmapPhaseType.DEVELOPMENT, "s",
                List.of(task("V1", 10, TaskScope.OPTIONAL, "D1"))));

        assertThat(problems(phases, 40)).anyMatch(p -> p.contains("DEVELOPMENT phase needs at least one MVP task"));
    }

    @Test
    void budgetDependsOnTimeframeAndWeeklyHours() {
        assertThat(RoadmapBudget.hours(ProjectDuration.WEEKEND, 40)).isEqualTo(16);
        assertThat(RoadmapBudget.hours(ProjectDuration.ONE_TO_TWO_WEEKS, 10)).isEqualTo(20);
        assertThat(RoadmapBudget.hours(ProjectDuration.ONE_MONTH, 10)).isEqualTo(40);
        assertThat(RoadmapBudget.hours(ProjectDuration.TWO_TO_THREE_MONTHS, 5)).isEqualTo(60);
        assertThat(RoadmapBudget.maxMvpHours(40)).isEqualTo(52);
    }
}
