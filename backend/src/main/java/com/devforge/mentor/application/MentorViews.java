package com.devforge.mentor.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.mentor.domain.MentorConversation;
import com.devforge.mentor.domain.MentorMessage;
import com.devforge.mentor.domain.MentorMessage.Role;

/** Read models of the mentor module. */
public final class MentorViews {

    private MentorViews() {
    }

    public record ConversationView(UUID id, UUID ideaId, @Nullable String title, int messageCount,
            Instant createdAt, Instant updatedAt) {

        static ConversationView of(MentorConversation c) {
            return new ConversationView(c.getId(), c.getIdeaId(), c.getTitle(), c.getMessageCount(),
                    c.getCreatedAt(), c.getUpdatedAt());
        }
    }

    public record MessageView(UUID id, int seq, Role role, String content, boolean truncated, @Nullable UUID taskId,
            Instant createdAt) {

        static MessageView of(MentorMessage m) {
            return new MessageView(m.getId(), m.getSeq(), m.getRole(), m.getContent(), m.isTruncated(),
                    m.getTaskId(), m.getCreatedAt());
        }
    }

    /** Messages oldest first; {@code hasMore} means older messages exist before the first one. */
    public record MessagePage(List<MessageView> items, boolean hasMore) {
    }

    public record Exchange(MessageView question, MessageView answer, ConversationView conversation) {
    }
}
