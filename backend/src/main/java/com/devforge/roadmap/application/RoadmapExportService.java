package com.devforge.roadmap.application;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.devforge.common.github.GitHubClient;
import com.devforge.common.github.GitHubClient.GitHubException;
import com.devforge.common.github.GitHubClient.Issue;
import com.devforge.common.ratelimit.RateLimiter;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.common.web.FieldValidationException;
import com.devforge.idea.application.IdeaService;
import com.devforge.roadmap.application.RoadmapViews.PhaseView;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.application.RoadmapViews.TaskView;

/**
 * Exports a roadmap as a Markdown file or as GitHub issues (one per open task). Issue numbers are
 * remembered per repository, so exporting again only creates issues for tasks that have none.
 */
@Service
public class RoadmapExportService {

    static final int GITHUB_EXPORTS_PER_HOUR = 10;
    static final int MAX_REPOSITORY = 140;
    private static final Pattern REPOSITORY = Pattern.compile(
            "([A-Za-z0-9][A-Za-z0-9-]{0,38})/([A-Za-z0-9._-]{1,100})");

    public record MarkdownExport(String filename, String content) {
    }

    public record ExportedIssue(UUID taskId, String title, int number, String url) {
    }

    /**
     * @param created  issues made by this export
     * @param existing open tasks that already had an issue in this repository
     * @param skipped  done or skipped tasks, which are not exported
     */
    public record GitHubExport(String repository, List<ExportedIssue> created, List<ExportedIssue> existing,
            int skipped) {
    }

    private final RoadmapService roadmapService;
    private final IdeaService ideaService;
    private final GitHubClient github;
    private final JdbcTemplate jdbc;
    private final RateLimiter rateLimiter;

    public RoadmapExportService(RoadmapService roadmapService, IdeaService ideaService, GitHubClient github,
            JdbcTemplate jdbc, RateLimiter rateLimiter) {
        this.roadmapService = roadmapService;
        this.ideaService = ideaService;
        this.github = github;
        this.jdbc = jdbc;
        this.rateLimiter = rateLimiter;
    }

    public boolean gitHubConfigured() {
        return github.configured();
    }

    public MarkdownExport markdown(UUID userId, UUID roadmapId) {
        RoadmapView roadmap = roadmapService.get(userId, roadmapId);
        String title = ideaTitle(userId, roadmap);
        return new MarkdownExport(slug(title) + "-roadmap-v" + roadmap.versionNo() + ".md",
                RoadmapMarkdown.render(title, roadmap));
    }

    /**
     * Creates an issue for every open task (in roadmap order) that has none in {@code repository}
     * yet. Each issue is recorded as soon as GitHub confirms it, so after a failure part-way an
     * export can simply be run again.
     */
    public GitHubExport toGitHub(UUID userId, UUID roadmapId, String repository) {
        if (!github.configured()) {
            throw new ApiException(ErrorCode.GITHUB_NOT_CONFIGURED,
                    "GitHub export is not configured. Set GITHUB_TOKEN on the server to enable it.");
        }
        Matcher match = REPOSITORY.matcher(repository.strip());
        if (repository.length() > MAX_REPOSITORY || !match.matches()) {
            throw new FieldValidationException("repository", "must look like owner/name");
        }
        String repo = repository.strip().toLowerCase(Locale.ROOT);
        RoadmapView roadmap = roadmapService.get(userId, roadmapId);
        rateLimiter.consume("github-export", userId.toString(), GITHUB_EXPORTS_PER_HOUR, Duration.ofHours(1));

        Map<UUID, ExportedIssue> issues = recorded(repo, roadmap);
        Map<UUID, String> titles = new HashMap<>();
        roadmap.phases().forEach(p -> p.tasks().forEach(t -> titles.put(t.id(), t.title())));
        List<ExportedIssue> created = new ArrayList<>();
        List<ExportedIssue> existing = new ArrayList<>();
        int skipped = 0;
        for (PhaseView phase : roadmap.phases()) {
            for (TaskView task : phase.tasks()) {
                if (!RoadmapSchedule.isOpen(task)) {
                    skipped++;
                    continue;
                }
                ExportedIssue known = issues.get(task.id());
                if (known != null) {
                    existing.add(known);
                    continue;
                }
                Issue issue;
                try {
                    issue = github.createIssue(match.group(1), match.group(2), task.title(),
                            issueBody(phase, task, titles, issues, roadmap.schedule()),
                            List.of("devforge", phase.phase().label().toLowerCase(Locale.ROOT)));
                } catch (GitHubException e) {
                    String progress = created.isEmpty() ? ""
                            : " " + created.size() + " issue(s) were created before the error; export again to "
                                    + "continue where it stopped.";
                    throw new ApiException(ErrorCode.GITHUB_EXPORT_FAILED, describe(e, repo) + progress);
                }
                jdbc.update("""
                        insert into roadmap_task_issues (task_id, repository, issue_number, issue_url)
                        values (?, ?, ?, ?) on conflict do nothing""", task.id(), repo, issue.number(), issue.url());
                ExportedIssue exported = new ExportedIssue(task.id(), task.title(), issue.number(), issue.url());
                issues.put(task.id(), exported);
                created.add(exported);
            }
        }
        return new GitHubExport(repo, created, existing, skipped);
    }

    private Map<UUID, ExportedIssue> recorded(String repo, RoadmapView roadmap) {
        Map<UUID, String> titles = new HashMap<>();
        roadmap.phases().forEach(p -> p.tasks().forEach(t -> titles.put(t.id(), t.title())));
        Map<UUID, ExportedIssue> found = new HashMap<>();
        if (titles.isEmpty()) {
            return found;
        }
        jdbc.query("""
                select task_id, issue_number, issue_url from roadmap_task_issues
                where repository = ? and task_id = any (?)""",
                rs -> {
                    UUID taskId = rs.getObject("task_id", UUID.class);
                    found.put(taskId, new ExportedIssue(taskId, titles.get(taskId), rs.getInt("issue_number"),
                            rs.getString("issue_url")));
                },
                repo, titles.keySet().toArray(UUID[]::new));
        return found;
    }

    static String issueBody(PhaseView phase, TaskView task, Map<UUID, String> titles,
            Map<UUID, ExportedIssue> issues, @Nullable RoadmapSchedule schedule) {
        StringBuilder body = new StringBuilder();
        if (task.description() != null && !task.description().isBlank()) {
            body.append(text(RoadmapMarkdown.block(task.description(), ""))).append("\n\n");
        }
        if (!task.acceptanceCriteria().isEmpty()) {
            body.append("**Done when**\n\n");
            task.acceptanceCriteria().forEach(c -> body.append("- [ ] ").append(text(RoadmapMarkdown.inline(c)))
                    .append('\n'));
            body.append('\n');
        }
        body.append("**Details**\n\n");
        body.append("- Phase: ").append(phase.phase().label()).append('\n');
        body.append("- Effort: ").append(task.effortHours()).append(" h · Priority: ").append(task.priority().label())
                .append(" · Scope: ").append(task.scope().label()).append('\n');
        List<String> after = task.dependsOn().stream().filter(titles::containsKey).map(id -> {
            ExportedIssue issue = issues.get(id);
            String title = text(RoadmapMarkdown.inline(titles.get(id)));
            return issue == null ? title : "#" + issue.number() + " " + title;
        }).toList();
        if (!after.isEmpty()) {
            body.append("- After: ").append(String.join(", ", after)).append('\n');
        }
        LocalDate estimate = schedule == null ? null : schedule.finishOf(task.id());
        if (estimate != null) {
            body.append("- Estimated finish: ").append(estimate).append('\n');
        }
        body.append("\n_Exported from DevForge._\n");
        return body.toString();
    }

    /**
     * Breaks {@code @name} mentions in model or user text: GitHub would notify whoever owns the
     * name. A zero-width space after the @ keeps the text readable.
     */
    static String text(String escaped) {
        return escaped.replace("@", "@​");
    }

    private String describe(GitHubException e, String repo) {
        return switch (e.status()) {
            case 0 -> "GitHub could not be reached. Please try again later.";
            case 401 -> "GitHub rejected the configured GITHUB_TOKEN (expired or revoked).";
            case 403 -> "GitHub refused to create issues in " + repo + ": the token may lack \"Issues: write\" "
                    + "access to it, or a rate limit was hit (" + e.getMessage() + ").";
            case 404 -> "Repository " + repo + " was not found, or the token cannot see it.";
            case 410 -> "Issues are disabled in " + repo + ".";
            default -> "GitHub returned an error (" + e.status() + "): " + e.getMessage();
        };
    }

    private String ideaTitle(UUID userId, RoadmapView roadmap) {
        return ideaService.titles(userId, List.of(roadmap.ideaId())).getOrDefault(roadmap.ideaId(), "Project");
    }

    static String slug(String title) {
        String slug = title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        if (slug.length() > 60) {
            slug = slug.substring(0, 60).replaceAll("-+$", "");
        }
        return slug.isEmpty() ? "project" : slug;
    }
}
