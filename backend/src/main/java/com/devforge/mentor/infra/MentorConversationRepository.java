package com.devforge.mentor.infra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.devforge.mentor.domain.MentorConversation;

public interface MentorConversationRepository extends JpaRepository<MentorConversation, UUID> {

    Optional<MentorConversation> findByIdAndUserId(UUID id, UUID userId);

    List<MentorConversation> findByUserIdAndIdeaIdOrderByUpdatedAtDesc(UUID userId, UUID ideaId);
}
