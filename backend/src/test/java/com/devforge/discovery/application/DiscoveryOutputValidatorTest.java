package com.devforge.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.discovery.application.DiscoveryOutputValidator.Expectations;
import com.devforge.idea.domain.Difficulty;
import com.devforge.support.AiOutputs;

import tools.jackson.databind.json.JsonMapper;

class DiscoveryOutputValidatorTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static DiscoveryOutput parse(List<Map<String, Object>> ideas) {
        return JSON.readValue(AiOutputs.output(ideas), DiscoveryOutput.class);
    }

    private static List<String> problems(List<Map<String, Object>> ideas, Expectations expectations) {
        return new DiscoveryOutputValidator(expectations).problems(parse(ideas));
    }

    @Test
    void acceptsDistinctValidIdeas() {
        assertThat(problems(AiOutputs.fourIdeas("ADVANCED", "ONE_MONTH"), Expectations.none())).isEmpty();
    }

    @Test
    void flagsNearDuplicateTitles() {
        List<Map<String, Object>> ideas = AiOutputs.fourIdeas("ADVANCED", "ONE_MONTH");
        ideas.get(1).put("title", "Release Notes Composer Pro");

        assertThat(problems(ideas, Expectations.none()))
                .anyMatch(p -> p.contains("variations of the same concept"));
    }

    @Test
    void flagsSameCategoryWithTheSameStack() {
        List<Map<String, Object>> ideas = AiOutputs.fourIdeas("ADVANCED", "ONE_MONTH");
        Map<String, Object> clone = new java.util.HashMap<>(ideas.get(0));
        clone.put("title", "Changelog Robot");
        clone.put("relevanceRank", 5);
        ideas.add(clone);

        assertThat(problems(ideas, Expectations.none()))
                .anyMatch(p -> p.contains("'Changelog Robot'") && p.contains("variations"));
    }

    @Test
    void flagsGenericTutorialIdeasAndMissingMvp() {
        List<Map<String, Object>> ideas = new ArrayList<>(AiOutputs.fourIdeas("ADVANCED", "ONE_MONTH"));
        ideas.get(0).put("title", "Simple To-Do List");
        ideas.get(1).put("features", List.of(
                Map.of("title", "A", "description", "a", "mvp", false),
                Map.of("title", "B", "description", "b", "mvp", false),
                Map.of("title", "C", "description", "c", "mvp", false)));

        List<String> problems = problems(ideas, Expectations.none());

        assertThat(problems).anyMatch(p -> p.contains("generic tutorial-style"));
        assertThat(problems).anyMatch(p -> p.contains("at least one feature as mvp"));
    }

    @Test
    void enforcesRequestedDifficultyDurationAndMustIncludes() {
        List<String> problems = problems(AiOutputs.fourIdeas("ADVANCED", "ONE_MONTH"),
                new Expectations(Difficulty.EXPERT, ProjectDuration.WEEKEND, true, false));

        assertThat(problems).anyMatch(p -> p.contains("must have difficulty EXPERT"));
        assertThat(problems).anyMatch(p -> p.contains("requested duration WEEKEND"));
        assertThat(problems).anyMatch(p -> p.contains("must include AI capabilities"));
    }

    @Test
    void flagsDuplicateRanks() {
        List<Map<String, Object>> ideas = AiOutputs.fourIdeas("ADVANCED", "ONE_MONTH");
        ideas.get(0).put("relevanceRank", 1);
        ideas.get(1).put("relevanceRank", 1);

        assertThat(problems(ideas, Expectations.none())).anyMatch(p -> p.contains("relevanceRank values"));
    }
}
