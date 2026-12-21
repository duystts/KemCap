package com.englishplatform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.englishplatform.ai.internal.client.AiClient;
import com.englishplatform.ai.internal.rag.KnowledgeCategory;
import com.englishplatform.ai.internal.rag.KnowledgeDoc;
import com.englishplatform.ai.internal.rag.KnowledgeDocRepository;
import com.englishplatform.ai.internal.rag.RagRetriever;
import com.englishplatform.ai.internal.service.AiAssistantService;
import com.englishplatform.catalog.OfferingCatalogApi;
import com.englishplatform.catalog.OfferingSummary;
import com.englishplatform.learning.PlacementSummary;
import com.englishplatform.learning.PlacementSummaryApi;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/** Unit test cho {@link RagRetriever} và {@link AiAssistantService} (không cần Docker/Ollama). */
class AiAssistantServiceTest {

  private AiClient aiClient;
  private KnowledgeDocRepository knowledgeRepo;
  private RagRetriever retriever;
  private com.englishplatform.learning.VocabApi vocabApi;
  private PlacementSummaryApi placementApi;
  private OfferingCatalogApi offeringCatalogApi;
  private AiAssistantService service;
  private ObjectMapper objectMapper;

  @BeforeEach
  void setUp() {
    aiClient = mock(AiClient.class);
    when(aiClient.chatModelName()).thenReturn("qwen2.5:3b");
    when(aiClient.embedModelName()).thenReturn("granite-embedding:278m");
    when(aiClient.providerName()).thenReturn("ollama");

    knowledgeRepo = mock(KnowledgeDocRepository.class);
    objectMapper = new ObjectMapper();
    retriever = new RagRetriever(objectMapper);
    vocabApi = mock(com.englishplatform.learning.VocabApi.class);
    placementApi = mock(PlacementSummaryApi.class);
    offeringCatalogApi = mock(OfferingCatalogApi.class);
    when(offeringCatalogApi.listOfferings()).thenReturn(List.of());
    service =
        new AiAssistantService(
            aiClient,
            knowledgeRepo,
            retriever,
            vocabApi,
            placementApi,
            offeringCatalogApi,
            objectMapper);
  }

  @Test
  void ragRetrieverHandlesVietnameseDiacriticsAndEmbeddings() {
    KnowledgeDoc cancelDoc =
        new KnowledgeDoc(
            "Chính sách hủy buổi học",
            KnowledgeCategory.POLICY,
            "Học viên hủy buổi học trước 12 giờ sẽ được hoàn lại 1 buổi.",
            true);
    KnowledgeDoc billingDoc =
        new KnowledgeDoc(
            "Ưu đãi nhiều tháng",
            KnowledgeCategory.BILLING,
            "Đăng ký gói 3 tháng giảm 10 phần trăm học phí.",
            true);
    cancelDoc.setEmbedding(retriever.serializeEmbedding(new float[] {0.9f, 0.1f}));
    billingDoc.setEmbedding(retriever.serializeEmbedding(new float[] {0.1f, 0.9f}));

    List<RagRetriever.ScoredDoc> hits =
        retriever.retrieve(
            "chinh sach huy buoi hoc",
            List.of(billingDoc, cancelDoc),
            new float[] {0.95f, 0.05f},
            2);
    assertThat(hits).isNotEmpty();
    assertThat(hits.getFirst().doc().getTitle()).isEqualTo("Chính sách hủy buổi học");
  }

  @Test
  void chatRagUsesAiAnswerAndFallsBackWhenOffline() {
    KnowledgeDoc doc =
        new KnowledgeDoc(
            "Cách đặt lịch học",
            KnowledgeCategory.BOOKING,
            "Vào mục Đặt lịch để chọn khung giờ rảnh của giáo viên.",
            true);
    when(knowledgeRepo.findByActiveTrueOrderByCategoryAscTitleAsc()).thenReturn(List.of(doc));
    when(aiClient.embed(anyString())).thenReturn(Optional.empty());
    when(aiClient.chat(anyString(), anyString(), anyBoolean()))
        .thenReturn(Optional.of("Bạn vào mục Đặt lịch để chọn giờ rảnh của giáo viên nhé."));

    AiAssistantService.AiChatResponseDto ok = service.chatRag("Làm sao đặt lịch học?");
    assertThat(ok.fallbackUsed()).isFalse();
    assertThat(ok.answer()).contains("Đặt lịch");
    assertThat(ok.sources()).hasSize(1);

    when(aiClient.chat(anyString(), anyString(), anyBoolean())).thenReturn(Optional.empty());
    AiAssistantService.AiChatResponseDto fallback = service.chatRag("Làm sao đặt lịch học?");
    assertThat(fallback.fallbackUsed()).isTrue();
    assertThat(fallback.answer()).contains("Cách đặt lịch học");
  }

  @Test
  void explainVocabParsesJsonAndFallsBackOnMalformedOutput() {
    when(vocabApi.levelOf("resilient")).thenReturn("B2");
    when(aiClient.chat(anyString(), anyString(), anyBoolean()))
        .thenReturn(
            Optional.of(
                """
                ```json
                {
                  "partOfSpeech": "adjective",
                  "ipa": "/rɪˈzɪl.jənt/",
                  "meaningVi": "kiên cường, nhanh hồi phục",
                  "definitionEn": "able to recover quickly from difficulties",
                  "examples": [{"en": "She is resilient.", "vi": "Cô ấy rất kiên cường."}],
                  "collocations": ["resilient mindset"],
                  "studyTip": "Nhớ gốc từ re- (lại) + salire (bật lên).",
                  "miniQuiz": {"question": "Resilient means?", "options": ["Weak", "Strong & adaptable", "Lazy", "Angry"], "correctIndex": 1}
                }
                ```
                """));

    AiAssistantService.VocabCardDto card = service.explainVocab("resilient", null, null);
    assertThat(card.fallbackUsed()).isFalse();
    assertThat(card.cefrLevel()).isEqualTo("B2");
    assertThat(card.meaningVi()).contains("kiên cường");
    assertThat(card.miniQuiz()).isNotNull();
    assertThat(card.miniQuiz().correctIndex()).isEqualTo(1);

    // JSON lỗi → fallback vẫn giữ đúng CEFR-J
    when(aiClient.chat(anyString(), anyString(), anyBoolean())).thenReturn(Optional.of("not json"));
    AiAssistantService.VocabCardDto fb = service.explainVocab("resilient", "Be resilient", null);
    assertThat(fb.fallbackUsed()).isTrue();
    assertThat(fb.cefrLevel()).isEqualTo("B2");
  }

  @Test
  void generateLearningPlanRequiresPlacementAndFallsBackCleanly() {
    UUID studentId = UUID.randomUUID();
    CurrentUser student = new CurrentUser(studentId, "STUDENT", "Student", "Asia/Ho_Chi_Minh");

    when(placementApi.placementForAi(student, studentId, null)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.generateLearningPlan(student, null, 5, null))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).code())
        .isEqualTo(ErrorCode.NO_PLACEMENT_RESULT);

    PlacementSummary summary =
        new PlacementSummary(
            UUID.randomUUID(),
            "A2",
            "A2",
            List.of("Thì hiện tại hoàn thành"),
            List.of("resilient", "schedule"),
            Map.of("LISTENING", "A2", "READING", "B1"));
    when(placementApi.placementForAi(student, studentId, null)).thenReturn(Optional.of(summary));
    when(aiClient.chat(anyString(), anyString(), anyBoolean())).thenReturn(Optional.empty());

    AiAssistantService.AiLearningPlanDto plan =
        service.generateLearningPlan(student, null, 6, "Giao tiếp công việc");
    assertThat(plan.fallbackUsed()).isTrue();
    assertThat(plan.currentCefr()).isEqualTo("A2");
    assertThat(plan.targetCefr()).isEqualTo("B1");
    assertThat(plan.weeklyHours()).isEqualTo(6);
    assertThat(plan.milestones()).hasSize(3);
  }

  @Test
  void generateLearningPlanUsesAttemptAimAndRecommendsMatchingPackages() {
    UUID studentId = UUID.randomUUID();
    UUID attemptId = UUID.randomUUID();
    CurrentUser student = new CurrentUser(studentId, "STUDENT", "Student", "Asia/Ho_Chi_Minh");

    PlacementSummary summary =
        new PlacementSummary(
            attemptId,
            "A2",
            "A2",
            List.of("Câu điều kiện"),
            List.of("allocate", "strategy"),
            Map.of("LISTENING", "A2", "READING", "B1"),
            true,
            "IELTS",
            "B2",
            "IELTS 6.5",
            "ELEMENTARY",
            5);
    when(placementApi.placementForAi(student, studentId, attemptId))
        .thenReturn(Optional.of(summary));
    when(aiClient.chat(anyString(), anyString(), anyBoolean())).thenReturn(Optional.empty());

    UUID ieltsPkgId = UUID.randomUUID();
    UUID talkPkgId = UUID.randomUUID();
    OfferingSummary ieltsOffering =
        new OfferingSummary(
            ieltsPkgId,
            UUID.randomUUID(),
            "IELTS",
            "Luyện thi IELTS 1 kèm 1",
            "IELTS 24 buổi × 60 phút",
            24,
            60,
            90,
            7_200_000L,
            List.of(
                new OfferingSummary.DiscountTierOption(3, 72, 270, 21_600_000L, 10, 19_440_000L)));
    OfferingSummary talkOffering =
        new OfferingSummary(
            talkPkgId,
            UUID.randomUUID(),
            "Giao tiếp",
            "Tiếng Anh giao tiếp 1 kèm 1",
            "Giao tiếp 12 buổi × 45 phút",
            12,
            45,
            90,
            3_000_000L,
            List.of());
    when(offeringCatalogApi.listOfferings()).thenReturn(List.of(talkOffering, ieltsOffering));

    AiAssistantService.AiLearningPlanDto plan =
        service.generateLearningPlan(student, null, attemptId, null, null, null, null);

    assertThat(plan.preliminary()).isTrue();
    assertThat(plan.goalType()).isEqualTo("IELTS");
    assertThat(plan.targetLabel()).isEqualTo("IELTS 6.5");
    assertThat(plan.currentCefr()).isEqualTo("A2");
    assertThat(plan.targetCefr()).isEqualTo("B2");
    assertThat(plan.weeklyHours()).isEqualTo(5);
    assertThat(plan.milestones()).hasSize(4);
    assertThat(plan.recommendedPackages()).hasSize(2);
    assertThat(plan.recommendedPackages().getFirst().packageId()).isEqualTo(ieltsPkgId);
    assertThat(plan.recommendedPackages().getFirst().fitBadge()).contains("IELTS");
    assertThat(plan.recommendedPackages().getFirst().recommendedMonths()).isEqualTo(3);
    assertThat(plan.recommendedPackages().getFirst().discountPercent()).isEqualTo(10);
  }
}
