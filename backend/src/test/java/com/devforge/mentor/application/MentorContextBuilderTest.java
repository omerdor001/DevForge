package com.devforge.mentor.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.mentor.application.MentorContextBuilder.HistoryMessage;
import com.devforge.mentor.application.MentorContextBuilder.Plan;
import com.devforge.mentor.domain.MentorMessage.Role;
import com.devforge.roadmap.application.RoadmapViews.PhaseView;
import com.devforge.roadmap.application.RoadmapViews.Progress;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.application.RoadmapViews.TaskView;
import com.devforge.roadmap.domain.RoadmapPhaseType;
import com.devforge.roadmap.domain.RoadmapStatus;
import com.devforge.roadmap.domain.TaskPriority;
import com.devforge.roadmap.domain.TaskScope;
import com.devforge.roadmap.domain.TaskStatus;

class MentorContextBuilderTest {

    /** Alternating user/assistant messages 1..n, each {@code length} characters long. */
    private static List<HistoryMessage> history(int n, int length) {
        List<HistoryMessage> messages = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            messages.add(new HistoryMessage(i, i % 2 == 1 ? Role.USER : Role.ASSISTANT, "x".repeat(length)));
        }
        return messages;
    }

    private static List<Integer> seqs(List<HistoryMessage> messages) {
        return messages.stream().map(HistoryMessage::seq).toList();
    }

    @Test
    void shortHistoriesAreSentWhole() {
        Plan plan = MentorContextBuilder.plan(history(4, 10), 16, 1000);
        assertThat(seqs(plan.window())).containsExactly(1, 2, 3, 4);
        assertThat(plan.toFold()).isEmpty();
        assertThat(MentorContextBuilder.plan(List.of(), 16, 1000).window()).isEmpty();
    }

    @Test
    void theWindowIsLimitedByMessageCountAndStartsWithAUserTurn() {
        // 20 messages, at most 5 in the window: 16..20 would start with an assistant turn (16), so 17..20.
        Plan plan = MentorContextBuilder.plan(history(20, 10), 5, 10_000);
        assertThat(seqs(plan.window())).containsExactly(17, 18, 19, 20);
        assertThat(seqs(plan.toFold())).hasSize(16).startsWith(1).endsWith(16);
    }

    @Test
    void theWindowIsLimitedByCharactersButKeepsTheNewestMessage() {
        Plan plan = MentorContextBuilder.plan(history(6, 100), 16, 250);
        assertThat(seqs(plan.window())).containsExactly(5, 6);
        assertThat(seqs(plan.toFold())).containsExactly(1, 2, 3, 4);

        Plan huge = MentorContextBuilder.plan(List.of(new HistoryMessage(1, Role.USER, "y".repeat(5000))), 16, 100);
        assertThat(seqs(huge.window())).containsExactly(1);
    }

    private static TaskView task(String title, TaskStatus status) {
        return new TaskView(UUID.randomUUID(), UUID.randomUUID(), title, "Do " + title, 3, TaskPriority.HIGH, status,
                TaskScope.MVP, List.of("It works"), List.of(), 0, false, null, 0);
    }

    private static RoadmapView roadmap(List<PhaseView> phases, Progress progress) {
        return new RoadmapView(UUID.randomUUID(), UUID.randomUUID(), 1, true, RoadmapStatus.SUCCEEDED,
                ProjectDuration.ONE_MONTH, 10, 40, null, "s", List.of(), phases, progress, null, null, Instant.now(),
                Instant.now(), null);
    }

    private static PhaseView phase(RoadmapPhaseType type, List<TaskView> tasks) {
        return new PhaseView(UUID.randomUUID(), type, "s", tasks, Progress.of(0, tasks.size(), 0, 0, 0, 0));
    }

    @Test
    void roadmapContextNamesTheCurrentPhaseAndListsItFirst() {
        RoadmapView roadmap = roadmap(List.of(
                phase(RoadmapPhaseType.PLANNING, List.of(task("Write stories", TaskStatus.DONE))),
                phase(RoadmapPhaseType.DESIGN, List.of(task("Design schema", TaskStatus.SKIPPED))),
                phase(RoadmapPhaseType.DEVELOPMENT, List.of(task("Build importer", TaskStatus.IN_PROGRESS)))),
                Progress.of(1, 2, 1, 2, 3, 6));

        String text = MentorContextBuilder.roadmap(roadmap);

        assertThat(text).contains("Roadmap progress: 50% (1 of 2 tasks done; MVP 1 of 2).")
                .contains("Current phase: Development.");
        assertThat(text.indexOf("[In progress] Development: Build importer"))
                .isLessThan(text.indexOf("[Done] Planning: Write stories"));
    }

    @Test
    void longRoadmapsAreCapped() {
        List<TaskView> tasks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            tasks.add(task("Task " + i, TaskStatus.TODO));
        }
        String text = MentorContextBuilder.roadmap(roadmap(List.of(phase(RoadmapPhaseType.DEVELOPMENT, tasks)),
                Progress.of(0, 50, 0, 50, 0, 150)));

        assertThat(text).contains("Task 39").doesNotContain("Task 40").contains("… and 10 more tasks");
    }

    @Test
    void finishedRoadmapsHaveNoCurrentPhase() {
        RoadmapView roadmap = roadmap(List.of(phase(RoadmapPhaseType.PLANNING, List.of(task("A", TaskStatus.DONE)))),
                Progress.of(1, 1, 1, 1, 3, 3));
        assertThat(MentorContextBuilder.currentPhase(roadmap)).isNull();
        assertThat(MentorContextBuilder.roadmap(roadmap)).contains("Current phase: all phases finished.");
    }
}
