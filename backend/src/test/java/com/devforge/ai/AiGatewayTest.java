package com.devforge.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.devforge.ai.provider.AIProvider;
import com.devforge.ai.provider.AiCompletion;
import com.devforge.ai.provider.AiCompletion.FinishReason;
import com.devforge.ai.provider.AiCompletionRequest;
import com.devforge.ai.provider.AiProviderException;
import com.devforge.ai.provider.ChatMessage;
import com.devforge.ai.provider.ModelTier;
import com.devforge.ai.usage.AiUsage.Outcome;
import com.devforge.ai.usage.UsageService;
import com.devforge.common.web.ErrorCode;

import jakarta.validation.Validation;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import tools.jackson.databind.json.JsonMapper;

class AiGatewayTest {

    record Answer(@NotBlank String text, @Min(1) int score) {
    }

    /** Scripted provider: each call takes the next step. */
    static final class StubProvider implements AIProvider {
        final Deque<Supplier<AiCompletion>> steps = new ArrayDeque<>();
        final List<AiCompletionRequest> received = new ArrayList<>();
        boolean configured = true;

        @Override
        public String id() {
            return "stub";
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public String modelFor(ModelTier tier) {
            return "stub-model";
        }

        @Override
        public AiCompletion complete(AiCompletionRequest request) {
            received.add(request);
            return steps.removeFirst().get();
        }

        StubProvider then(String content) {
            steps.add(() -> new AiCompletion(content, "stub-model", 10, 20, FinishReason.STOP, null));
            return this;
        }

        StubProvider thenFinish(FinishReason reason) {
            steps.add(() -> new AiCompletion("{}", "stub-model", 10, 20, reason, "no"));
            return this;
        }

        StubProvider thenThrow(boolean transientFailure) {
            steps.add(() -> {
                throw new AiProviderException("boom", transientFailure, Duration.ofMillis(1), null);
            });
            return this;
        }
    }

    private final StubProvider provider = new StubProvider();
    private final UsageService usage = mock(UsageService.class);
    private final AiGateway gateway = new AiGateway(List.of(provider),
            new AiProperties("stub", null, new AiProperties.Retry(2, Duration.ofMillis(1), Duration.ofMillis(5)),
                    new AiProperties.Limits(10, 2, 0, 10, 10, 60), Map.of()),
            usage, Validation.buildDefaultValidatorFactory().getValidator(), JsonMapper.builder().build());

    private StructuredCall<Answer> call(StructuredCall.OutputValidator<Answer> validator) {
        return new StructuredCall<>(UUID.randomUUID(), "test.op", "test", 1,
                List.of(ChatMessage.system("rules"), ChatMessage.user("question")), Answer.class,
                ModelTier.STANDARD, 500, validator, UUID.randomUUID());
    }

    @Test
    void returnsParsedOutputAndRecordsUsage() {
        provider.then("{\"text\":\"hello\",\"score\":3}");

        AiGateway.Result<Answer> result = gateway.generate(call(StructuredCall.OutputValidator.none()));

        assertThat(result.value()).isEqualTo(new Answer("hello", 3));
        assertThat(result.attempts()).isEqualTo(1);
        assertThat(provider.received.getFirst().jsonSchema().path("properties").has("score")).isTrue();
        verify(usage).record(any(), eq("stub-model"), any(), anyLong(), eq(Outcome.SUCCESS));
    }

    @Test
    void repairsBeanValidationAndDomainProblemsOnce() {
        provider.then("{\"text\":\"\",\"score\":0}").then("{\"text\":\"ok\",\"score\":2}");

        AiGateway.Result<Answer> result = gateway.generate(call(a -> a.score() < 2 ? List.of("score too low") : List.of()));

        assertThat(result.attempts()).isEqualTo(2);
        List<ChatMessage> repairMessages = provider.received.get(1).messages();
        assertThat(repairMessages).hasSize(4);
        assertThat(repairMessages.get(2).role()).isEqualTo(ChatMessage.Role.ASSISTANT);
        assertThat(repairMessages.get(3).content()).contains("Field 'score'").contains("Field 'text'");
    }

    @Test
    void domainRulesRunOnlyAfterBeanValidationPasses() {
        provider.then("{\"text\":\"ok\",\"score\":1}").then("{\"text\":\"ok\",\"score\":5}");

        gateway.generate(call(a -> a.score() < 5 ? List.of("Score must be 5.") : List.of()));

        assertThat(provider.received.get(1).messages().get(3).content()).contains("- Score must be 5.");
    }

    @Test
    void givesUpAfterOneRepair() {
        provider.then("nope").then("still nope");

        assertThatThrownBy(() -> gateway.generate(call(StructuredCall.OutputValidator.none())))
                .isInstanceOfSatisfying(AiException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.AI_INVALID_OUTPUT));
        verify(usage, times(2)).record(any(), any(), any(), anyLong(), eq(Outcome.INVALID_OUTPUT));
    }

    @Test
    void retriesTransientFailuresButNotPermanentOnes() {
        provider.thenThrow(true).thenThrow(true).then("{\"text\":\"ok\",\"score\":1}");
        assertThat(gateway.generate(call(StructuredCall.OutputValidator.none())).value().text()).isEqualTo("ok");

        provider.received.clear();
        provider.thenThrow(false);
        assertThatThrownBy(() -> gateway.generate(call(StructuredCall.OutputValidator.none())))
                .isInstanceOfSatisfying(AiException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.AI_PROVIDER_UNAVAILABLE));
        assertThat(provider.received).hasSize(1);
    }

    @Test
    void refusalsAndTruncationAreNotRepaired() {
        provider.thenFinish(FinishReason.REFUSAL);
        assertThatThrownBy(() -> gateway.generate(call(StructuredCall.OutputValidator.none())))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AI_REFUSED));

        provider.thenFinish(FinishReason.LENGTH);
        assertThatThrownBy(() -> gateway.generate(call(StructuredCall.OutputValidator.none())))
                .isInstanceOfSatisfying(AiException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.AI_INVALID_OUTPUT));
        assertThat(provider.received).hasSize(2);
    }

    @Test
    void failsFastWhenNotConfiguredOrOverBudget() {
        provider.configured = false;
        assertThatThrownBy(() -> gateway.generate(call(StructuredCall.OutputValidator.none())))
                .isInstanceOfSatisfying(AiException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.AI_PROVIDER_NOT_CONFIGURED));

        provider.configured = true;
        when(usage.budgetExceeded(any())).thenReturn(true);
        assertThatThrownBy(() -> gateway.generate(call(StructuredCall.OutputValidator.none())))
                .isInstanceOfSatisfying(AiException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.AI_BUDGET_EXCEEDED));
        assertThat(provider.received).isEmpty();
        verify(usage, never()).record(any(), any(), any(), anyLong(), any());
    }
}
