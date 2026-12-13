package com.devforge.mentor.domain;

import java.time.Instant;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A mentor conversation about one idea. {@code messageCount} doubles as the sequence counter for
 * messages; the {@code version} column makes two concurrent sends to the same conversation fail
 * fast instead of interleaving.
 */
@Entity
@Table(name = "mentor_conversations")
public class MentorConversation {

    public static final int MAX_TITLE = 120;
    public static final int MAX_SUMMARY = 8000;

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "idea_id", nullable = false, updatable = false)
    private UUID ideaId;

    @Column(length = MAX_TITLE)
    private String title;

    @Column(length = MAX_SUMMARY)
    private String summary;

    @Column(name = "summarized_through", nullable = false)
    private int summarizedThrough;

    @Column(name = "message_count", nullable = false)
    private int messageCount;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MentorConversation() {
    }

    public MentorConversation(UUID userId, UUID ideaId, @Nullable String title, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.ideaId = ideaId;
        this.title = title;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Reserves the next sequence number for a new message. */
    public int nextSeq(Instant now) {
        this.messageCount++;
        this.updatedAt = now;
        return messageCount;
    }

    /** Replaces the rolling summary; it now covers every message up to {@code throughSeq}. */
    public void fold(String newSummary, int throughSeq) {
        this.summary = newSummary;
        this.summarizedThrough = throughSeq;
    }

    public void titleIfMissing(String candidate) {
        if (title == null || title.isBlank()) {
            this.title = candidate;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getIdeaId() {
        return ideaId;
    }

    public @Nullable String getTitle() {
        return title;
    }

    public @Nullable String getSummary() {
        return summary;
    }

    public int getSummarizedThrough() {
        return summarizedThrough;
    }

    public int getMessageCount() {
        return messageCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
