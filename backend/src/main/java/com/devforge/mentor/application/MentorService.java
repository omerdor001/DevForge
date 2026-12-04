package com.devforge.mentor.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.devforge.ai.AiException;
import com.devforge.ai.AiGateway;
import com.devforge.ai.AiProperties;
import com.devforge.ai.TextCall;
import com.devforge.ai.prompt.PromptRegistry;
import com.devforge.ai.provider.ChatMessage;
import com.devforge.ai.provider.ModelTier;
import com.devforge.common.ratelimit.RateLimiter;
import com.devforge.common.text.TextSanitizer;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.common.web.FieldValidationException;
import com.devforge.idea.application.IdeaService;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.mentor.application.MentorContextBuilder.HistoryMessage;
import com.devforge.mentor.application.MentorContextBuilder.Plan;
import com.devforge.mentor.application.MentorViews.ConversationView;
import com.devforge.mentor.application.MentorViews.Exchange;
import com.devforge.mentor.application.MentorViews.MessagePage;
import com.devforge.mentor.application.MentorViews.MessageView;
import com.devforge.mentor.domain.MentorConversation;
import com.devforge.mentor.domain.MentorMessage;
import com.devforge.mentor.domain.MentorMessage.Role;
import com.devforge.mentor.infra.MentorConversationRepository;
import com.devforge.mentor.infra.MentorMessageRepository;
import com.devforge.profile.application.ProfileService;
import com.devforge.profile.application.ProfileSummaryBuilder;
import com.devforge.roadmap.application.RoadmapService;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.application.RoadmapViews.TaskView;

/**
 * Project-aware mentor conversations. Sending a message is synchronous: the context is built from
 * the idea, its current roadmap and the conversation, older turns are folded into the rolling
 * summary when needed (FAST tier), the answer is generated (STANDARD tier), and only then are the
 * question and the answer stored together, so a failed call leaves no half-finished exchange.
 */
@Service
public class MentorService {

    public static final String FAMILY = "mentor";
    static final int MAX_ANSWER_TOKENS = 2_000;
    static final int MAX_SUMMARY_TOKENS = 800;
    static final int MAX_PAGE = 50;
    static final int TITLE_LENGTH = 60;

    private final MentorConversationRepository conversations;
    private final MentorMessageRepository messages;
    private final IdeaService ideaService;
    private final RoadmapService roadmapService;
    private final ProfileService profileService;
    private final AiGateway gateway;
    private final PromptRegistry prompts;
    private final RateLimiter rateLimiter;
    private final AiProperties.Limits limits;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final int promptVersion;

    public MentorService(MentorConversationRepository conversations, MentorMessageRepository messages,
            IdeaService ideaService, RoadmapService roadmapService, ProfileService profileService, AiGateway gateway,
            PromptRegistry prompts, RateLimiter rateLimiter, AiProperties properties, TransactionTemplate transaction,
            Clock clock, @Value("${devforge.ai.prompt-versions.mentor:1}") int promptVersion) {
        this.conversations = conversations;
        this.messages = messages;
        this.ideaService = ideaService;
        this.roadmapService = roadmapService;
        this.profileService = profileService;
        this.gateway = gateway;
        this.prompts = prompts;
        this.rateLimiter = rateLimiter;
        this.limits = properties.limits();
        this.transaction = transaction;
        this.clock = clock;
        this.promptVersion = promptVersion;
        for (String part : List.of("system", "context", "summarize")) {
            if (!prompts.has(FAMILY, promptVersion, part)) {
                throw new IllegalStateException("Missing prompt template " + FAMILY + "/v" + promptVersion + "." + part);
            }
        }
    }

    @Transactional
    public ConversationView create(UUID userId, UUID ideaId, @Nullable String title) {
        requireIdea(userId, ideaId);
        String cleaned = TextSanitizer.singleLine(title, MentorConversation.MAX_TITLE);
        MentorConversation conversation = new MentorConversation(userId, ideaId,
                cleaned == null || cleaned.isBlank() ? null : cleaned, clock.instant());
        return ConversationView.of(conversations.save(conversation));
    }

    @Transactional(readOnly = true)
    public List<ConversationView> list(UUID userId, UUID ideaId) {
        requireIdea(userId, ideaId);
        return conversations.findByUserIdAndIdeaIdOrderByUpdatedAtDesc(userId, ideaId).stream()
                .map(ConversationView::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public ConversationView get(UUID userId, UUID conversationId) {
        return ConversationView.of(find(userId, conversationId));
    }

    @Transactional
    public void delete(UUID userId, UUID conversationId) {
        conversations.delete(find(userId, conversationId));
    }

    /** A page of messages older than {@code beforeSeq} (or the newest ones), returned oldest first. */
    @Transactional(readOnly = true)
    public MessagePage messages(UUID userId, UUID conversationId, @Nullable Integer beforeSeq, int size) {
        MentorConversation conversation = find(userId, conversationId);
        int limit = Math.clamp(size, 1, MAX_PAGE);
        int before = beforeSeq == null ? conversation.getMessageCount() + 1 : beforeSeq;
        List<MentorMessage> newestFirst = messages.findByConversationIdAndSeqLessThanOrderBySeqDesc(
                conversationId, before, PageRequest.of(0, limit + 1));
        boolean hasMore = newestFirst.size() > limit;
        List<MessageView> page = new ArrayList<>(newestFirst.stream().limit(limit).map(MessageView::of).toList());
        java.util.Collections.reverse(page);
        return new MessagePage(page, hasMore);
    }

    /**
     * Asks the mentor. {@code taskId} optionally names a task of the idea's current roadmap that
     * the question is about (quick actions such as "Break down this task").
     */
    public Exchange send(UUID userId, UUID conversationId, String content, @Nullable UUID taskId) {
        if (content != null && content.length() > MentorMessage.MAX_USER_CONTENT) {
            throw new FieldValidationException("content",
                    "must be at most " + MentorMessage.MAX_USER_CONTENT + " characters");
        }
        String question = TextSanitizer.multiLine(content, MentorMessage.MAX_USER_CONTENT);
        if (question == null || question.isBlank()) {
            throw new FieldValidationException("content", "must not be blank");
        }
        MentorConversation conversation = transaction.execute(status -> find(userId, conversationId));
        IdeaDetailView idea = ideaService.find(userId, conversation.getIdeaId())
                .orElseThrow(() -> ApiException.notFound("Idea"));
        RoadmapView roadmap = roadmapService.findCurrent(userId, idea.summary().id()).orElse(null);
        TaskView focus = taskId == null ? null : findTask(roadmap, taskId);
        if (!gateway.isConfigured()) {
            throw AiException.notConfigured();
        }
        rateLimiter.consume("mentor", userId.toString(), limits.mentorPerHour(), Duration.ofHours(1));

        List<HistoryMessage> history = messages
                .findByConversationIdAndSeqGreaterThanOrderBySeqAsc(conversationId, conversation.getSummarizedThrough())
                .stream()
                .map(m -> new HistoryMessage(m.getSeq(), m.getRole(), m.getContent()))
                .toList();
        Plan plan = MentorContextBuilder.plan(history, MentorContextBuilder.MAX_HISTORY_MESSAGES,
                MentorContextBuilder.MAX_HISTORY_CHARS);
        String summary = conversation.getSummary();
        Integer foldedThrough = null;
        if (!plan.toFold().isEmpty()) {
            summary = summarize(userId, conversationId, summary, plan.toFold());
            foldedThrough = plan.toFold().getLast().seq();
        }

        List<ChatMessage> chat = new ArrayList<>();
        chat.add(ChatMessage.system(prompts.render(FAMILY, promptVersion, "system", Map.of())));
        String project = MentorContextBuilder.project(idea, roadmap, focus);
        String profile = profileService.find(userId).map(ProfileSummaryBuilder::build).orElse(null);
        chat.add(ChatMessage.system(prompts.render(FAMILY, promptVersion, "context", Map.of(
                "project", profile == null ? project : project + "\n\nDeveloper profile:\n" + profile,
                "summary", summary == null || summary.isBlank() ? "(none yet)" : summary))));
        for (HistoryMessage m : plan.window()) {
            chat.add(m.role() == Role.USER ? ChatMessage.user(m.content()) : ChatMessage.assistant(m.content()));
        }
        chat.add(ChatMessage.user(question));

        String promptId = FAMILY + ".chat";
        AiGateway.TextResult answer = gateway.chat(new TextCall(userId, promptId, promptId, promptVersion, chat,
                ModelTier.STANDARD, MAX_ANSWER_TOKENS, conversationId));

        String newSummary = summary;
        Integer through = foldedThrough;
        int expectedCount = conversation.getMessageCount();
        return transaction.execute(status -> {
            MentorConversation current = find(userId, conversationId);
            if (current.getMessageCount() != expectedCount) {
                throw new ApiException(ErrorCode.CONFLICT_VERSION,
                        "Another message was sent to this conversation meanwhile. Reload and try again.");
            }
            Instant now = clock.instant();
            if (through != null) {
                current.fold(TextSanitizer.multiLine(newSummary, MentorConversation.MAX_SUMMARY), through);
            }
            current.titleIfMissing(TextSanitizer.singleLine(question, TITLE_LENGTH));
            MentorMessage asked = messages.save(new MentorMessage(conversationId, current.nextSeq(now), Role.USER,
                    question, false, focus == null ? null : focus.id(), null, now));
            String text = TextSanitizer.multiLine(answer.text(), MentorMessage.MAX_ASSISTANT_CONTENT);
            boolean cut = answer.truncated() || answer.text().length() > MentorMessage.MAX_ASSISTANT_CONTENT;
            MentorMessage answered = messages.save(new MentorMessage(conversationId, current.nextSeq(now),
                    Role.ASSISTANT, text, cut, focus == null ? null : focus.id(), answer.model(), now));
            conversations.saveAndFlush(current);
            return new Exchange(MessageView.of(asked), MessageView.of(answered), ConversationView.of(current));
        });
    }

    private String summarize(UUID userId, UUID conversationId, @Nullable String summary, List<HistoryMessage> fold) {
        String transcript = fold.stream()
                .map(m -> (m.role() == Role.USER ? "Developer: " : "Mentor: ") + m.content())
                .collect(Collectors.joining("\n\n"));
        String promptId = FAMILY + ".summarize";
        String prompt = prompts.render(FAMILY, promptVersion, "summarize", Map.of(
                "summary", summary == null || summary.isBlank() ? "(empty)" : summary,
                "messages", transcript));
        return gateway.chat(new TextCall(userId, promptId, promptId, promptVersion, List.of(ChatMessage.user(prompt)),
                ModelTier.FAST, MAX_SUMMARY_TOKENS, conversationId)).text();
    }

    private static TaskView findTask(@Nullable RoadmapView roadmap, UUID taskId) {
        if (roadmap != null) {
            for (var phase : roadmap.phases()) {
                for (TaskView task : phase.tasks()) {
                    if (task.id().equals(taskId)) {
                        return task;
                    }
                }
            }
        }
        throw new FieldValidationException("taskId", "must be a task of this project's current roadmap");
    }

    private MentorConversation find(UUID userId, UUID conversationId) {
        return conversations.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> ApiException.notFound("Conversation"));
    }

    private void requireIdea(UUID userId, UUID ideaId) {
        if (ideaService.find(userId, ideaId).isEmpty()) {
            throw ApiException.notFound("Idea");
        }
    }
}
