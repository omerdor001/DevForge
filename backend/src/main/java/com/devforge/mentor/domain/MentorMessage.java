package com.devforge.mentor.domain;

import java.time.Instant;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/** One message of a mentor conversation, immutable once written. */
@Entity
@Table(name = "mentor_messages")
public class MentorMessage implements Persistable<UUID> {

    public enum Role { USER, ASSISTANT }

    /** Longest question a user can send. */
    public static final int MAX_USER_CONTENT = 8000;
    /** Longest stored answer; longer answers are cut. */
    public static final int MAX_ASSISTANT_CONTENT = 20000;

    @Id
    private UUID id;

    @Column(name = "conversation_id", nullable = false, updatable = false)
    private UUID conversationId;

    @Column(nullable = false, updatable = false)
    private int seq;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private Role role;

    @Column(nullable = false, length = MAX_ASSISTANT_CONTENT, updatable = false)
    private String content;

    @Column(nullable = false, updatable = false)
    private boolean truncated;

    @Column(name = "task_id", updatable = false)
    private UUID taskId;

    @Column(length = 60, updatable = false)
    private String model;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Transient
    private boolean persisted;

    protected MentorMessage() {
    }

    public MentorMessage(UUID conversationId, int seq, Role role, String content, boolean truncated,
            @Nullable UUID taskId, @Nullable String model, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.conversationId = conversationId;
        this.seq = seq;
        this.role = role;
        this.content = content;
        this.truncated = truncated;
        this.taskId = taskId;
        this.model = model;
        this.createdAt = createdAt;
    }

    @PostLoad
    @PostPersist
    void markPersisted() {
        this.persisted = true;
    }

    @Override
    public boolean isNew() {
        return !persisted;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public int getSeq() {
        return seq;
    }

    public Role getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public boolean isTruncated() {
        return truncated;
    }

    public @Nullable UUID getTaskId() {
        return taskId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
