package com.devforge.mentor.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.common.security.AuthenticatedUser;
import com.devforge.mentor.application.MentorService;
import com.devforge.mentor.application.MentorViews.ConversationView;
import com.devforge.mentor.application.MentorViews.Exchange;
import com.devforge.mentor.application.MentorViews.MessagePage;
import com.devforge.mentor.application.MentorViews.MessageView;
import com.devforge.mentor.domain.MentorConversation;
import com.devforge.mentor.domain.MentorMessage;
import com.devforge.mentor.domain.MentorMessage.Role;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Mentor")
public class MentorController {

    private final MentorService mentorService;

    public MentorController(MentorService mentorService) {
        this.mentorService = mentorService;
    }

    public record CreateConversationRequest(
            @Schema(nullable = true, description = "Optional; set from the first question otherwise.")
            @Size(max = MentorConversation.MAX_TITLE) String title) {
    }

    public record SendMessageRequest(
            @NotNull @Size(max = MentorMessage.MAX_USER_CONTENT) String content,
            @Schema(nullable = true, description = "A task of the idea's current roadmap the question is about.")
            UUID taskId) {
    }

    public record ConversationResponse(UUID id, UUID ideaId, @Schema(nullable = true) String title, int messageCount,
            Instant createdAt, Instant updatedAt) {

        static ConversationResponse from(ConversationView v) {
            return new ConversationResponse(v.id(), v.ideaId(), v.title(), v.messageCount(), v.createdAt(),
                    v.updatedAt());
        }
    }

    @Schema(description = "Assistant content is Markdown; render it without raw HTML.")
    public record MessageResponse(UUID id, int seq, Role role, String content,
            @Schema(description = "The answer hit the length limit and is incomplete.") boolean truncated,
            @Schema(nullable = true) UUID taskId, Instant createdAt) {

        static MessageResponse from(MessageView v) {
            return new MessageResponse(v.id(), v.seq(), v.role(), v.content(), v.truncated(), v.taskId(),
                    v.createdAt());
        }
    }

    @Schema(description = "Oldest first. When hasMore, request ?before=<seq of the first item> for older messages.")
    public record MessagePageResponse(List<MessageResponse> items, boolean hasMore) {

        static MessagePageResponse from(MessagePage page) {
            return new MessagePageResponse(page.items().stream().map(MessageResponse::from).toList(), page.hasMore());
        }
    }

    public record ExchangeResponse(MessageResponse question, MessageResponse answer,
            ConversationResponse conversation) {

        static ExchangeResponse from(Exchange e) {
            return new ExchangeResponse(MessageResponse.from(e.question()), MessageResponse.from(e.answer()),
                    ConversationResponse.from(e.conversation()));
        }
    }

    @PostMapping("/ideas/{ideaId}/mentor/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Start a mentor conversation about the idea")
    public ConversationResponse create(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID ideaId,
            @Valid @RequestBody(required = false) CreateConversationRequest body) {
        return ConversationResponse.from(mentorService.create(user.id(), ideaId, body == null ? null : body.title()));
    }

    @GetMapping("/ideas/{ideaId}/mentor/conversations")
    @Operation(summary = "Mentor conversations about the idea, most recently active first")
    public List<ConversationResponse> list(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID ideaId) {
        return mentorService.list(user.id(), ideaId).stream().map(ConversationResponse::from).toList();
    }

    @GetMapping("/mentor/conversations/{conversationId}")
    @Operation(summary = "A mentor conversation")
    public ConversationResponse get(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID conversationId) {
        return ConversationResponse.from(mentorService.get(user.id(), conversationId));
    }

    @DeleteMapping("/mentor/conversations/{conversationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a conversation and its messages")
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID conversationId) {
        mentorService.delete(user.id(), conversationId);
    }

    @GetMapping("/mentor/conversations/{conversationId}/messages")
    @Operation(summary = "Messages, newest page first (cursor: before = a message seq)")
    public MessagePageResponse messages(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID conversationId, @RequestParam(required = false) Integer before,
            @RequestParam(defaultValue = "30") int size) {
        return MessagePageResponse.from(mentorService.messages(user.id(), conversationId, before, size));
    }

    @PostMapping("/mentor/conversations/{conversationId}/messages")
    @Operation(summary = "Ask the mentor", description = "Synchronous: returns the stored question and answer. "
            + "Rate limited; content at most 8000 characters. 409 CONFLICT_VERSION if another message was sent to "
            + "the conversation meanwhile.")
    public ExchangeResponse send(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID conversationId,
            @Valid @RequestBody SendMessageRequest body) {
        return ExchangeResponse.from(mentorService.send(user.id(), conversationId, body.content(), body.taskId()));
    }
}
