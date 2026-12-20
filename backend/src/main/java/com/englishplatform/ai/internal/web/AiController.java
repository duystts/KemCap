package com.englishplatform.ai.internal.web;

import com.englishplatform.ai.internal.rag.KnowledgeCategory;
import com.englishplatform.ai.internal.service.AiAssistantService;
import com.englishplatform.ai.internal.service.AiKnowledgeService;
import com.englishplatform.shared.ratelimit.RateLimiter;
import com.englishplatform.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** {@code /api/v1/ai} — trợ lý AI local (Ollama): RAG website, lộ trình học, từ vựng CEFR-J. */
@RestController
@RequestMapping("/api/v1/ai")
class AiController {

  private static final Duration AI_WINDOW = Duration.ofMinutes(1);
  private static final int AI_CHAT_LIMIT_PER_MIN = 20;
  private static final int AI_VOCAB_LIMIT_PER_MIN = 30;
  private static final int AI_PLAN_LIMIT_PER_MIN = 10;

  private final AiAssistantService assistant;
  private final AiKnowledgeService knowledge;
  private final RateLimiter rateLimiter;

  AiController(
      AiAssistantService assistant, AiKnowledgeService knowledge, RateLimiter rateLimiter) {
    this.assistant = assistant;
    this.knowledge = knowledge;
    this.rateLimiter = rateLimiter;
  }

  record ChatRequest(@NotBlank @Size(max = 1000) String question) {}

  record VocabExplainRequest(
      @NotBlank @Size(max = 80) String word,
      @Size(max = 300) String contextSentence,
      @Size(max = 20) String targetCefr) {}

  record LearningPlanRequest(
      UUID studentId,
      UUID attemptId,
      Integer weeklyHours,
      @Size(max = 300) String goalNote,
      @Size(max = 20) String targetCefr,
      @Size(max = 32) String goalType) {}

  record KnowledgeDocRequest(
      @NotBlank @Size(max = 200) String title,
      @NotNull KnowledgeCategory category,
      @NotBlank @Size(max = 5000) String content,
      Boolean active) {}

  @GetMapping("/status")
  @PreAuthorize("isAuthenticated()")
  AiAssistantService.AiStatusDto status() {
    return assistant.status();
  }

  @PostMapping("/chat")
  @PreAuthorize("isAuthenticated()")
  AiAssistantService.AiChatResponseDto chat(@Valid @RequestBody ChatRequest request) {
    rateLimiter.acquireOrThrow(
        "ai-chat", CurrentUser.require().id().toString(), AI_CHAT_LIMIT_PER_MIN, AI_WINDOW);
    return assistant.chatRag(request.question());
  }

  @PostMapping("/vocab/explain")
  @PreAuthorize("isAuthenticated()")
  AiAssistantService.VocabCardDto explainVocab(@Valid @RequestBody VocabExplainRequest request) {
    rateLimiter.acquireOrThrow(
        "ai-vocab", CurrentUser.require().id().toString(), AI_VOCAB_LIMIT_PER_MIN, AI_WINDOW);
    return assistant.explainVocab(request.word(), request.contextSentence(), request.targetCefr());
  }

  @PostMapping("/learning-plan")
  @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
  AiAssistantService.AiLearningPlanDto learningPlan(
      @Valid @RequestBody(required = false) LearningPlanRequest request) {
    CurrentUser actor = CurrentUser.require();
    rateLimiter.acquireOrThrow("ai-plan", actor.id().toString(), AI_PLAN_LIMIT_PER_MIN, AI_WINDOW);
    LearningPlanRequest r =
        request == null ? new LearningPlanRequest(null, null, null, null, null, null) : request;
    return assistant.generateLearningPlan(
        actor,
        r.studentId(),
        r.attemptId(),
        r.weeklyHours(),
        r.goalNote(),
        r.targetCefr(),
        r.goalType());
  }

  @GetMapping("/knowledge")
  @PreAuthorize("hasRole('ADMIN')")
  List<AiKnowledgeService.KnowledgeDocDto> listKnowledge() {
    return knowledge.listAll();
  }

  @PostMapping("/knowledge")
  @PreAuthorize("hasRole('ADMIN')")
  @ResponseStatus(HttpStatus.CREATED)
  AiKnowledgeService.KnowledgeDocDto createKnowledge(
      @Valid @RequestBody KnowledgeDocRequest request) {
    return knowledge.create(
        request.title(),
        request.category(),
        request.content(),
        request.active() == null || request.active());
  }

  @PutMapping("/knowledge/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  AiKnowledgeService.KnowledgeDocDto updateKnowledge(
      @PathVariable UUID id, @Valid @RequestBody KnowledgeDocRequest request) {
    return knowledge.update(
        id,
        request.title(),
        request.category(),
        request.content(),
        request.active() == null || request.active());
  }

  @DeleteMapping("/knowledge/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteKnowledge(@PathVariable UUID id) {
    knowledge.delete(id);
  }

  @PostMapping("/knowledge/reindex")
  @PreAuthorize("hasRole('ADMIN')")
  Map<String, Integer> reindexKnowledge() {
    return Map.of("embeddedCount", knowledge.reindexAll());
  }
}
