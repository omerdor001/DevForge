package com.devforge.roadmap.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.common.github.GitHubClient;
import com.devforge.common.github.GitHubProperties;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.roadmap.application.RoadmapViews.PhaseView;
import com.devforge.roadmap.application.RoadmapViews.Progress;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.application.RoadmapViews.TaskView;
import com.devforge.roadmap.domain.RoadmapPhaseType;
import com.devforge.roadmap.domain.RoadmapStatus;
import com.devforge.roadmap.domain.TaskPriority;
import com.devforge.roadmap.domain.TaskScope;
import com.devforge.roadmap.domain.TaskStatus;

import tools.jackson.databind.json.JsonMapper;

class RoadmapExportUnitTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-07");

    private static TaskView task(String title, int hours, TaskStatus status, List<UUID> dependsOn) {
        return new TaskView(UUID.randomUUID(), UUID.randomUUID(), title, "", hours, TaskPriority.HIGH, status,
                TaskScope.MVP, List.of(), dependsOn, 0, false, null, 0);
    }

    private static PhaseView phase(RoadmapPhaseType type, TaskView... tasks) {
        return new PhaseView(UUID.randomUUID(), type, "Goal.", List.of(tasks), Progress.of(List.of(tasks)));
    }

    // ------------------------------------------------------------------ schedule

    @Test
    void scheduleSkipsDoneAndSkippedTasksAndRoundsUpToWholeDays() {
        TaskView done = task("Done", 5, TaskStatus.DONE, List.of());
        TaskView first = task("First", 3, TaskStatus.IN_PROGRESS, List.of());
        TaskView skipped = task("Skipped", 8, TaskStatus.SKIPPED, List.of());
        TaskView second = task("Second", 10, TaskStatus.TODO, List.of());
        PhaseView planning = phase(RoadmapPhaseType.PLANNING, done, first);
        PhaseView testing = phase(RoadmapPhaseType.TESTING, skipped);
        PhaseView deployment = phase(RoadmapPhaseType.DEPLOYMENT, second);

        RoadmapSchedule schedule = RoadmapSchedule.of(List.of(planning, testing, deployment), 7, TODAY);

        // 7 h/week = 1 h/day: 3 h -> 3 days, 13 h -> 13 days.
        assertThat(schedule.remainingHours()).isEqualTo(13);
        assertThat(schedule.finishOf(first.id())).isEqualTo(TODAY.plusDays(3));
        assertThat(schedule.finishOf(second.id())).isEqualTo(TODAY.plusDays(13));
        assertThat(schedule.finishOf(done.id())).isNull();
        assertThat(schedule.finishOfPhase(testing.id())).isNull();
        assertThat(schedule.finishOfPhase(deployment.id())).isEqualTo(TODAY.plusDays(13));
        assertThat(schedule.finish()).isEqualTo(TODAY.plusDays(13));
        assertThat(RoadmapSchedule.daysFor(1, 10)).isEqualTo(1);
        assertThat(RoadmapSchedule.daysFor(0, 10)).isZero();
    }

    @Test
    void scheduleHasNoFinishWhenNothingIsOpen() {
        RoadmapSchedule schedule = RoadmapSchedule.of(
                List.of(phase(RoadmapPhaseType.PLANNING, task("Done", 5, TaskStatus.DONE, List.of()))), 10, TODAY);
        assertThat(schedule.finish()).isNull();
        assertThat(schedule.remainingHours()).isZero();
        assertThat(schedule.tasks()).isEmpty();
    }

    // ------------------------------------------------------------------ markdown

    @Test
    void markdownEscapesTextSoItCannotInjectStructure() {
        assertThat(RoadmapMarkdown.inline("# Title [link](http://x) <script> *bold* `code`"))
                .isEqualTo("\\# Title \\[link\\](http://x) \\<script\\> \\*bold\\* \\`code\\`");
        assertThat(RoadmapMarkdown.inline("two\nlines")).isEqualTo("two lines");
        assertThat(RoadmapMarkdown.block("## heading\n- item", "  ")).isEqualTo("  \\#\\# heading\n  - item");
    }

    @Test
    void markdownRendersStatusesDependenciesAndEstimates() {
        TaskView first = task("Write stories", 3, TaskStatus.TODO, List.of());
        TaskView second = task("Skip me", 2, TaskStatus.SKIPPED, List.of(first.id()));
        PhaseView planning = phase(RoadmapPhaseType.PLANNING, first, second);
        RoadmapSchedule schedule = RoadmapSchedule.of(List.of(planning), 7, TODAY);
        RoadmapView view = new RoadmapView(UUID.randomUUID(), UUID.randomUUID(), 2, true, RoadmapStatus.SUCCEEDED,
                ProjectDuration.ONE_MONTH, 7, 28, null, "Plan *well*.", List.of("Solo developer"),
                List.of(planning), Progress.of(planning.tasks()), null, null, Instant.now(), Instant.now(), schedule);

        String md = RoadmapMarkdown.render("My <App>", view);

        assertThat(md).startsWith("# My \\<App\\>: roadmap\n\nVersion 2 · ")
                .contains("Estimated finish: **2026-12-10** (3 h left at 7 h/week, estimated on 2026-12-07)")
                .contains("Plan \\*well\\*.")
                .contains("- Solo developer")
                .contains("- [ ] **Write stories** · 3 h · High · MVP\n  - Estimated finish 2026-12-10")
                .contains("- [ ] ~~**Skip me**~~ · 2 h · High · MVP · skipped\n  - After: Write stories");
    }

    // ------------------------------------------------------------------ export service

    @Test
    void issueTextBreaksMentionsSoGitHubNotifiesNobody() {
        assertThat(RoadmapExportService.text("ask @octocat and @team")).isEqualTo("ask @​octocat and @​team");

        TaskView task = new TaskView(UUID.randomUUID(), UUID.randomUUID(), "Review", "Ping @alice for review.", 2,
                TaskPriority.LOW, TaskStatus.TODO, TaskScope.OPTIONAL, List.of("Signed off by @bob"), List.of(), 0,
                false, null, 0);
        String body = RoadmapExportService.issueBody(phase(RoadmapPhaseType.TESTING, task), task, Map.of(),
                Map.of(), null);
        assertThat(body).doesNotContain("@alice").doesNotContain("@bob")
                .contains("Ping @​alice for review.").contains("- [ ] Signed off by @​bob");
    }

    @Test
    void fileNamesAreSafeSlugs() {
        assertThat(RoadmapExportService.slug("Home Energy Tracker")).isEqualTo("home-energy-tracker");
        assertThat(RoadmapExportService.slug("  ../Évé: C++ & Rust!! ")).isEqualTo("v-c-rust");
        assertThat(RoadmapExportService.slug("日本語")).isEqualTo("project");
        assertThat(RoadmapExportService.slug("x".repeat(80))).hasSize(60);
    }

    @Test
    void gitHubExportWithoutATokenIsReportedAsNotConfigured() {
        GitHubClient unconfigured = new GitHubClient(
                new GitHubProperties(null, "https://api.github.com", java.time.Duration.ofSeconds(1),
                        java.time.Duration.ofSeconds(1)), JsonMapper.builder().build());
        RoadmapExportService service = new RoadmapExportService(null, null, unconfigured, null, null);

        assertThat(service.gitHubConfigured()).isFalse();
        assertThatThrownBy(() -> service.toGitHub(UUID.randomUUID(), UUID.randomUUID(), "o/r"))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.GITHUB_NOT_CONFIGURED));
    }
}
