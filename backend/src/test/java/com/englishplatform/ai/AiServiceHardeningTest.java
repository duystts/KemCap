package com.englishplatform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.englishplatform.ai.internal.client.AiClient;
import com.englishplatform.ai.internal.rag.KnowledgeCategory;
import com.englishplatform.ai.internal.rag.KnowledgeDoc;
import com.englishplatform.ai.internal.rag.KnowledgeDocRepository;
import com.englishplatform.ai.internal.rag.RagRetriever;
import com.englishplatform.ai.internal.service.AiAssistantService;
import com.englishplatform.ai.internal.service.AiKnowledgeService;
import com.englishplatform.shared.security.CurrentUser;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/** Kiểm chứng không giữ DB transaction trong lúc gọi HTTP Ollama (embed/chat). */
class AiServiceHardeningTest {

  private static class TrackingTxManager implements PlatformTransactionManager {
    final AtomicBoolean active = new AtomicBoolean(false);
    final AtomicInteger commits = new AtomicInteger(0);

    @Override
    public TransactionStatus getTransaction(TransactionDefinition definition) {
      active.set(true);
      return new SimpleTransactionStatus();
    }

    @Override
    public void commit(TransactionStatus status) {
      active.set(false);
      commits.incrementAndGet();
    }

    @Override
    public void rollback(TransactionStatus status) {
      active.set(false);
    }
  }

  @Test
  void aiAssistantServiceDoesNotWrapOllamaCallsInTransactional() throws NoSuchMethodException {
    assertThat(AiAssistantService.class.isAnnotationPresent(Transactional.class)).isFalse();
    for (Method method :
        List.of(
            AiAssistantService.class.getMethod("status"),
            AiAssistantService.class.getMethod("chatRag", String.class),
            AiAssistantService.class.getMethod(
                "generateLearningPlan", CurrentUser.class, UUID.class, Integer.class, String.class),
            AiAssistantService.class.getMethod(
                "generateLearningPlan",
                CurrentUser.class,
                UUID.class,
                UUID.class,
                Integer.class,
                String.class,
                String.class,
                String.class))) {
      assertThat(method.isAnnotationPresent(Transactional.class))
          .as("Method %s must not hold @Transactional across Ollama HTTP calls", method.getName())
          .isFalse();
    }
  }

  @Test
  void knowledgeServiceEmbedsOutsideTransactions() throws NoSuchMethodException {
    assertThat(
            AiKnowledgeService.class
                .getMethod(
                    "create", String.class, KnowledgeCategory.class, String.class, boolean.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
    assertThat(
            AiKnowledgeService.class
                .getMethod(
                    "update",
                    UUID.class,
                    String.class,
                    KnowledgeCategory.class,
                    String.class,
                    boolean.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
    assertThat(
            AiKnowledgeService.class
                .getMethod("reindexAll")
                .isAnnotationPresent(Transactional.class))
        .isFalse();

    KnowledgeDocRepository repo = mock(KnowledgeDocRepository.class);
    AiClient aiClient = mock(AiClient.class);
    RagRetriever retriever = new RagRetriever(new ObjectMapper());
    TrackingTxManager txManager = new TrackingTxManager();
    TransactionTemplate txTemplate = new TransactionTemplate(txManager);

    AiKnowledgeService service = new AiKnowledgeService(repo, aiClient, retriever, txTemplate);

    AtomicInteger embedCalls = new AtomicInteger(0);
    when(aiClient.embed(anyString()))
        .thenAnswer(
            inv -> {
              assertThat(txManager.active.get())
                  .as("aiClient.embed() must execute outside DB transaction")
                  .isFalse();
              embedCalls.incrementAndGet();
              return Optional.of(new float[] {0.1f, 0.2f});
            });

    when(repo.save(any(KnowledgeDoc.class))).thenAnswer(inv -> inv.getArgument(0));

    // create
    AiKnowledgeService.KnowledgeDocDto created =
        service.create("Tài liệu", KnowledgeCategory.GENERAL, "Nội dung", true);
    assertThat(created.hasEmbedding()).isTrue();
    assertThat(embedCalls.get()).isEqualTo(1);
    assertThat(txManager.commits.get()).isZero();

    // update
    KnowledgeDoc existing = new KnowledgeDoc("Cũ", KnowledgeCategory.GENERAL, "Nội dung cũ", true);
    UUID id = existing.getId();
    when(repo.existsById(id)).thenReturn(true);
    when(repo.findById(id)).thenReturn(Optional.of(existing));

    AiKnowledgeService.KnowledgeDocDto updated =
        service.update(id, "Mới", KnowledgeCategory.POLICY, "Nội dung mới", true);
    assertThat(updated.title()).isEqualTo("Mới");
    assertThat(updated.hasEmbedding()).isTrue();
    assertThat(embedCalls.get()).isEqualTo(2);
    assertThat(txManager.commits.get()).isEqualTo(1);

    // reindexAll
    when(repo.findAllByOrderByCategoryAscTitleAsc()).thenReturn(List.of(existing));
    int count = service.reindexAll();
    assertThat(count).isEqualTo(1);
    assertThat(embedCalls.get()).isEqualTo(3);
    assertThat(txManager.commits.get()).isEqualTo(2);
    verify(repo).findAllByOrderByCategoryAscTitleAsc();
  }
}
