package com.englishplatform.ai.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.englishplatform.ai.internal.service.AiAssistantService;
import com.englishplatform.ai.internal.service.AiKnowledgeService;
import com.englishplatform.shared.ratelimit.InMemoryRateLimiter;
import com.englishplatform.shared.ratelimit.RateLimitProperties;
import com.englishplatform.shared.ratelimit.RateLimiter;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class AiControllerRateLimitTest {

  private AiAssistantService assistant;
  private RateLimiter rateLimiter;
  private AiController controller;
  private UUID userId;

  @BeforeEach
  void setUp() {
    userId = UUID.randomUUID();
    assistant = mock(AiAssistantService.class);
    AiKnowledgeService knowledge = mock(AiKnowledgeService.class);
    rateLimiter =
        new InMemoryRateLimiter(
            Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.UTC),
            new RateLimitProperties(0, 0, 0, 0, null, 0, null, 0, 0, 1000));
    controller = new AiController(assistant, knowledge, rateLimiter);

    Jwt jwt =
        Jwt.withTokenValue("test-token")
            .header("alg", "none")
            .subject(userId.toString())
            .claim(CurrentUser.CLAIM_ROLE, "STUDENT")
            .claim(CurrentUser.CLAIM_NAME, "Học viên Test")
            .claim(CurrentUser.CLAIM_TIMEZONE, "Asia/Ho_Chi_Minh")
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

    when(assistant.chatRag(anyString()))
        .thenReturn(new AiAssistantService.AiChatResponseDto("ok", List.of(), "qwen", false));
    when(assistant.explainVocab(anyString(), any(), any()))
        .thenReturn(
            new AiAssistantService.VocabCardDto(
                "hello",
                "A1",
                "noun",
                "/həˈloʊ/",
                "xin chào",
                "greeting",
                List.of(),
                List.of(),
                "tip",
                null,
                "qwen",
                false));
    when(assistant.generateLearningPlan(any(), any(), any(), any(), any(), any(), any()))
        .thenReturn(
            new AiAssistantService.AiLearningPlanDto(
                UUID.randomUUID(),
                "A2",
                "B1",
                "COMMUNICATION",
                null,
                false,
                4,
                "sum",
                List.of(),
                List.of(),
                List.of(),
                "qwen",
                false));
  }

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void chatEnforces20RequestsPerMinutePerUser() {
    var req = new AiController.ChatRequest("Cách đặt lịch học?");
    for (int i = 0; i < 20; i++) {
      assertThat(controller.chat(req).answer()).isEqualTo("ok");
    }
    assertThatThrownBy(() -> controller.chat(req))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).code())
        .isEqualTo(ErrorCode.RATE_LIMITED);
    verify(assistant, times(20)).chatRag(anyString());
  }

  @Test
  void vocabExplainEnforces30RequestsPerMinutePerUser() {
    var req = new AiController.VocabExplainRequest("hello", null, "A2");
    for (int i = 0; i < 30; i++) {
      assertThat(controller.explainVocab(req).word()).isEqualTo("hello");
    }
    assertThatThrownBy(() -> controller.explainVocab(req))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).code())
        .isEqualTo(ErrorCode.RATE_LIMITED);
    verify(assistant, times(30)).explainVocab(anyString(), any(), any());
  }

  @Test
  void learningPlanEnforces10RequestsPerMinutePerUser() {
    var req = new AiController.LearningPlanRequest(userId, null, 4, null, "B1", "COMMUNICATION");
    for (int i = 0; i < 10; i++) {
      assertThat(controller.learningPlan(req).targetCefr()).isEqualTo("B1");
    }
    assertThatThrownBy(() -> controller.learningPlan(req))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).code())
        .isEqualTo(ErrorCode.RATE_LIMITED);
    verify(assistant, times(10))
        .generateLearningPlan(any(), any(), any(), any(), any(), any(), any());
  }
}
