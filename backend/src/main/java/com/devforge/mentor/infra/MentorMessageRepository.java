package com.devforge.mentor.infra;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.devforge.mentor.domain.MentorMessage;

public interface MentorMessageRepository extends JpaRepository<MentorMessage, UUID> {

    /** Newest first, older than {@code beforeSeq}; callers reverse for display. */
    List<MentorMessage> findByConversationIdAndSeqLessThanOrderBySeqDesc(UUID conversationId, int beforeSeq,
            Pageable pageable);

    /** Messages after the summarised prefix, oldest first (the candidates for the context window). */
    List<MentorMessage> findByConversationIdAndSeqGreaterThanOrderBySeqAsc(UUID conversationId, int afterSeq);
}
