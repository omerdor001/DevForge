package com.devforge.housekeeping;

import java.sql.Timestamp;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes data nobody needs any more. Each step is set-based SQL so the job stays cheap as data
 * grows. The idea and history purges delete in batches, each committed on its own, so the first
 * run after a retention is configured does not hold one long transaction (measured in
 * docs/performance/explain-review.md). Expired sessions are not handled here: Spring Session's own cleanup runs
 * every 15 minutes ({@code spring.session.jdbc.cleanup-cron}).
 */
@Service
public class HousekeepingService {

    private static final Logger log = LoggerFactory.getLogger(HousekeepingService.class);

    /** Rows per delete statement (and transaction) in the batched purges. */
    static final int BATCH_SIZE = 1000;

    private final JdbcTemplate jdbc;

    public HousekeepingService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Result(int ideas, int requests, int technologies) {
    }

    /**
     * Ideas created before {@code cutoff} that are not saved and have no roadmap or mentor
     * conversation, then history entries left without ideas. Ideas that are explored keep their
     * comparisons readable through the stored snapshot.
     */
    public int purgeUnsavedIdeas(Instant cutoff) {
        return purgeUnsavedIdeas(cutoff, BATCH_SIZE);
    }

    int purgeUnsavedIdeas(Instant cutoff, int batchSize) {
        return inBatches("""
                delete from project_ideas where id in (
                    select i.id from project_ideas i
                    where i.created_at < ?
                      and not exists (select 1 from saved_projects s where s.idea_id = i.id)
                      and not exists (select 1 from project_roadmaps r where r.idea_id = i.id)
                      and not exists (select 1 from mentor_conversations c where c.idea_id = i.id)
                    limit ?)""", cutoff, batchSize);
    }

    /** Finished history entries older than {@code cutoff} that no longer have any ideas. */
    public int purgeEmptyRequests(Instant cutoff) {
        return purgeEmptyRequests(cutoff, BATCH_SIZE);
    }

    int purgeEmptyRequests(Instant cutoff, int batchSize) {
        return inBatches("""
                delete from discovery_requests where id in (
                    select d.id from discovery_requests d
                    where d.created_at < ?
                      and d.status in ('SUCCEEDED', 'FAILED')
                      and not exists (select 1 from project_ideas i where i.discovery_request_id = d.id)
                    limit ?)""", cutoff, batchSize);
    }

    /** Repeats a delete of at most {@code batchSize} rows until a batch comes back short. */
    private int inBatches(String sql, Instant cutoff, int batchSize) {
        Timestamp before = Timestamp.from(cutoff);
        int total = 0;
        int deleted;
        do {
            deleted = jdbc.update(sql, before, batchSize);
            total += deleted;
        } while (deleted == batchSize);
        return total;
    }

    /** Custom (non-curated) technologies that no profile and no idea refers to any more. */
    @Transactional
    public int purgeUnusedTechnologies() {
        return jdbc.update("""
                delete from technologies t
                where not t.curated
                  and not exists (select 1 from profile_technologies p where p.technology_id = t.id)
                  and not exists (select 1 from project_technologies p where p.technology_id = t.id)""");
    }

    /** Runs every step; {@code ideaCutoff} null skips the idea and history purge. */
    public Result run(Instant ideaCutoff) {
        int ideas = 0;
        int requests = 0;
        if (ideaCutoff != null) {
            ideas = purgeUnsavedIdeas(ideaCutoff);
            requests = purgeEmptyRequests(ideaCutoff);
        }
        int technologies = purgeUnusedTechnologies();
        log.info("Housekeeping: deleted {} unsaved idea(s), {} empty history entr(ies), {} unused technolog(ies)",
                ideas, requests, technologies);
        return new Result(ideas, requests, technologies);
    }
}
