package com.englishplatform.ai.internal.service;

import com.englishplatform.ai.internal.client.AiClient;
import com.englishplatform.ai.internal.rag.KnowledgeCategory;
import com.englishplatform.ai.internal.rag.KnowledgeDoc;
import com.englishplatform.ai.internal.rag.KnowledgeDocRepository;
import com.englishplatform.ai.internal.rag.RagRetriever;
import com.englishplatform.catalog.OfferingCatalogApi;
import com.englishplatform.catalog.OfferingSummary;
import com.englishplatform.learning.PlacementSummary;
import com.englishplatform.learning.PlacementSummaryApi;
import com.englishplatform.learning.VocabApi;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Trợ lý AI local (Ollama) cho 3 tác vụ: hỏi đáp website (RAG), tạo kế hoạch phát triển + gợi ý gói
 * học từ test đầu vào và giải thích/ôn tập từ vựng theo chuẩn CEFR-J. Mọi tác vụ đều có fallback an
 * toàn khi Ollama chưa chạy hoặc trả JSON chưa chuẩn.
 */
@Service
public class AiAssistantService {

  public record AiStatusDto(
      String provider,
      String chatModel,
      String embedModel,
      boolean ollamaReachable,
      long knowledgeDocCount) {}

  public record RagSourceDto(UUID id, String title, KnowledgeCategory category, double score) {}

  public record AiChatResponseDto(
      String answer, List<RagSourceDto> sources, String model, boolean fallbackUsed) {}

  public record VocabExampleDto(String en, String vi) {}

  public record VocabQuizDto(String question, List<String> options, int correctIndex) {}

  public record VocabCardDto(
      String word,
      String cefrLevel,
      String partOfSpeech,
      String ipa,
      String meaningVi,
      String definitionEn,
      List<VocabExampleDto> examples,
      List<String> collocations,
      String studyTip,
      VocabQuizDto miniQuiz,
      String model,
      boolean fallbackUsed) {}

  public record PlanMilestoneDto(
      String title,
      String duration,
      List<String> focusSkills,
      List<String> activities,
      List<String> vocabFocus) {}

  public record RecommendedPackageDto(
      UUID packageId,
      String courseName,
      String packageName,
      int sessions,
      int sessionMinutes,
      int validityDays,
      long priceVnd,
      int recommendedMonths,
      int recommendedSessions,
      int recommendedValidityDays,
      long listPriceVnd,
      int discountPercent,
      long finalPriceVnd,
      int matchScore,
      String fitBadge,
      String reason,
      List<OfferingSummary.DiscountTierOption> discountTiers) {}

  public record AiLearningPlanDto(
      UUID attemptId,
      String currentCefr,
      String targetCefr,
      String goalType,
      String targetLabel,
      boolean preliminary,
      int weeklyHours,
      String summary,
      List<PlanMilestoneDto> milestones,
      List<String> studyTips,
      List<RecommendedPackageDto> recommendedPackages,
      String model,
      boolean fallbackUsed) {}

  private static final List<String> CEFR_ORDER =
      List.of("BELOW_A1", "A1", "A2", "B1", "B2", "C1", "C2");
  private static final Pattern CEFR_TOKEN = Pattern.compile("\\b(A1|A2|B1|B2|C1|C2)\\b");
  private static final Pattern IELTS_SCORE = Pattern.compile("ielts\\s*([4-9](?:\\.5)?)");
  private static final Pattern TOEIC_SCORE = Pattern.compile("toeic\\s*([3-9]\\d{2})");

  private final AiClient aiClient;
  private final KnowledgeDocRepository knowledgeRepo;
  private final RagRetriever retriever;
  private final VocabApi vocabApi;
  private final PlacementSummaryApi placementSummaryApi;
  private final OfferingCatalogApi offeringCatalogApi;
  private final ObjectMapper objectMapper;

  public AiAssistantService(
      AiClient aiClient,
      KnowledgeDocRepository knowledgeRepo,
      RagRetriever retriever,
      VocabApi vocabApi,
      PlacementSummaryApi placementSummaryApi,
      OfferingCatalogApi offeringCatalogApi,
      ObjectMapper objectMapper) {
    this.aiClient = aiClient;
    this.knowledgeRepo = knowledgeRepo;
    this.retriever = retriever;
    this.vocabApi = vocabApi;
    this.placementSummaryApi = placementSummaryApi;
    this.offeringCatalogApi = offeringCatalogApi;
    this.objectMapper = objectMapper;
  }

  @Transactional(readOnly = true)
  public AiStatusDto status() {
    return new AiStatusDto(
        aiClient.providerName(),
        aiClient.chatModelName(),
        aiClient.embedModelName(),
        aiClient.isAvailable(),
        knowledgeRepo.countByActiveTrue());
  }

  @Transactional(readOnly = true)
  public AiChatResponseDto chatRag(String question) {
    if (question == null || question.isBlank()) {
      throw BusinessException.validation("question", "Vui lòng nhập câu hỏi");
    }
    List<KnowledgeDoc> activeDocs = knowledgeRepo.findByActiveTrueOrderByCategoryAscTitleAsc();
    float[] queryVec = aiClient.embed(question).orElse(null);
    List<RagRetriever.ScoredDoc> hits = retriever.retrieve(question, activeDocs, queryVec, 3);
    List<RagSourceDto> sources =
        hits.stream()
            .map(
                h ->
                    new RagSourceDto(
                        h.doc().getId(),
                        h.doc().getTitle(),
                        h.doc().getCategory(),
                        Math.round(h.score() * 100.0) / 100.0))
            .toList();

    if (hits.isEmpty()) {
      return new AiChatResponseDto(
          "Mình chưa tìm thấy thông tin phù hợp trong tài liệu hướng dẫn của website. Bạn có thể "
              + "gửi yêu cầu tư vấn tại mục Tư vấn để giáo vụ hỗ trợ trực tiếp nhé.",
          List.of(),
          aiClient.chatModelName(),
          true);
    }

    StringBuilder context = new StringBuilder();
    for (int i = 0; i < hits.size(); i++) {
      KnowledgeDoc d = hits.get(i).doc();
      context
          .append("[")
          .append(i + 1)
          .append("] ")
          .append(d.getTitle())
          .append(": ")
          .append(d.getContent())
          .append("\n");
    }

    String systemPrompt =
        "Bạn là trợ lý hỗ trợ của nền tảng học tiếng Anh 1 kèm 1. Chỉ trả lời dựa trên TÀI LIỆU "
            + "CUNG CẤP dưới đây bằng tiếng Việt ngắn gọn, rõ ràng, thân thiện. Nếu tài liệu không "
            + "đề cập, hãy nói rõ là chưa có thông tin và gợi ý liên hệ giáo vụ; không bịa đặt.";
    String userPrompt = "TÀI LIỆU CUNG CẤP:\n" + context + "\nCÂU HỎI: " + question.trim();

    Optional<String> aiAnswer = aiClient.chat(systemPrompt, userPrompt, false);
    if (aiAnswer.isPresent()) {
      return new AiChatResponseDto(aiAnswer.get(), sources, aiClient.chatModelName(), false);
    }

    StringBuilder fallback = new StringBuilder("Thông tin từ tài liệu hướng dẫn:\n");
    for (RagRetriever.ScoredDoc h : hits) {
      fallback
          .append("- ")
          .append(h.doc().getTitle())
          .append(": ")
          .append(h.doc().getContent())
          .append("\n");
    }
    return new AiChatResponseDto(
        fallback.toString().trim(), sources, aiClient.chatModelName(), true);
  }

  public VocabCardDto explainVocab(String word, String contextSentence, String targetCefr) {
    if (word == null || word.isBlank()) {
      throw BusinessException.validation("word", "Vui lòng nhập từ vựng cần tra");
    }
    String cleanWord = word.trim();
    if (cleanWord.length() > 80) {
      throw BusinessException.validation("word", "Từ vựng tối đa 80 ký tự");
    }
    String cefrLevel = vocabApi.levelOf(cleanWord);
    String levelHint = targetCefr != null && !targetCefr.isBlank() ? targetCefr.trim() : cefrLevel;

    String systemPrompt =
        "Bạn là trợ lý từ vựng tiếng Anh cho người Việt. Trả về DUY NHẤT JSON hợp lệ (không "
            + "markdown) theo schema: {\"partOfSpeech\":\"noun|verb|adj|...\",\"ipa\":\"/.../\","
            + "\"meaningVi\":\"nghĩa tiếng Việt ngắn gọn\",\"definitionEn\":\"short English "
            + "definition\",\"examples\":[{\"en\":\"...\",\"vi\":\"...\"}],\"collocations\":"
            + "[\"...\"],\"studyTip\":\"mẹo ghi nhớ ngắn\",\"miniQuiz\":{\"question\":\"...\","
            + "\"options\":[\"A\",\"B\",\"C\",\"D\"],\"correctIndex\":0}}.";
    StringBuilder userPrompt =
        new StringBuilder("Giải thích từ tiếng Anh: \"")
            .append(cleanWord)
            .append("\" (mức CEFR-J hệ thống: ")
            .append(cefrLevel)
            .append(", trình độ người học: ")
            .append(levelHint)
            .append(").");
    if (contextSentence != null && !contextSentence.isBlank()) {
      userPrompt.append(" Ngữ cảnh gặp từ: \"").append(contextSentence.trim()).append("\".");
    }

    Optional<String> raw = aiClient.chat(systemPrompt, userPrompt.toString(), true);
    if (raw.isPresent()) {
      Optional<VocabCardDto> parsed = parseVocabJson(raw.get(), cleanWord, cefrLevel);
      if (parsed.isPresent()) {
        return parsed.get();
      }
    }
    return fallbackVocabCard(cleanWord, cefrLevel, contextSentence);
  }

  @Transactional(readOnly = true)
  public AiLearningPlanDto generateLearningPlan(
      CurrentUser actor, UUID requestedStudentId, Integer weeklyHours, String goalNote) {
    return generateLearningPlan(actor, requestedStudentId, null, weeklyHours, goalNote, null, null);
  }

  @Transactional(readOnly = true)
  public AiLearningPlanDto generateLearningPlan(
      CurrentUser actor,
      UUID requestedStudentId,
      UUID attemptId,
      Integer weeklyHours,
      String goalNote,
      String requestedTargetCefr,
      String requestedGoalType) {
    UUID studentId =
        actor.hasRole("STUDENT")
            ? actor.id()
            : requestedStudentId != null ? requestedStudentId : throwMissingStudentId();

    PlacementSummary summary =
        placementSummaryApi
            .placementForAi(actor, studentId, attemptId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NO_PLACEMENT_RESULT));

    int hours =
        weeklyHours != null
            ? weeklyHours
            : summary.aimWeeklyHours() != null ? summary.aimWeeklyHours() : 4;
    if (hours < 1 || hours > 30) {
      throw BusinessException.validation("weeklyHours", "Số giờ học mỗi tuần phải từ 1 đến 30");
    }

    String currentCefr = normalizeCefr(summary.overallCefr(), "BELOW_A1");
    String effectiveGoalType = resolveGoalType(requestedGoalType, summary.aimGoalType(), goalNote);
    String effectiveTargetLabel =
        goalNote != null && !goalNote.isBlank()
            ? goalNote.trim()
            : summary.aimTargetLabel() != null && !summary.aimTargetLabel().isBlank()
                ? summary.aimTargetLabel().trim()
                : null;
    String targetCefr =
        resolveTargetCefr(
            currentCefr, requestedTargetCefr, summary.aimTargetCefr(), effectiveTargetLabel);

    List<RecommendedPackageDto> recommendedPackages =
        recommendPackages(currentCefr, targetCefr, effectiveGoalType, effectiveTargetLabel, hours);

    String systemPrompt =
        "Bạn là chuyên gia thiết kế lộ trình học tiếng Anh 1 kèm 1. Dựa trên kết quả test đầu "
            + "vào và mục tiêu (aim) của học viên, hãy trả về DUY NHẤT JSON hợp lệ (không "
            + "markdown) theo schema: {\"summary\":\"tóm tắt 1-2 câu tiếng Việt\","
            + "\"milestones\":[{\"title\":\"...\",\"duration\":\"Tuần 1-2\","
            + "\"focusSkills\":[\"...\"],\"activities\":[\"...\"],\"vocabFocus\":[\"...\"]}],"
            + "\"studyTips\":[\"...\"]}. Tạo 3 đến 4 chặng thực tế bám sát mục tiêu.";
    StringBuilder userPrompt =
        new StringBuilder("Kết quả test đầu vào:\n")
            .append("- Trình độ hiện tại: ")
            .append(currentCefr)
            .append(summary.preliminary() ? " (kết quả sơ bộ, câu tự luận đang chờ chấm)" : "")
            .append(" -> Mục tiêu CEFR: ")
            .append(targetCefr);
    if (effectiveGoalType != null) {
      userPrompt
          .append("\n- Nhóm mục tiêu: ")
          .append(goalLabel(effectiveGoalType))
          .append(" (")
          .append(effectiveGoalType)
          .append(")");
    }
    if (effectiveTargetLabel != null) {
      userPrompt.append("\n- Đích đến cụ thể: ").append(effectiveTargetLabel);
    }
    userPrompt
        .append("\n- Mức từ vựng CEFR-J: ")
        .append(summary.vocabLevel() == null ? "Chưa xác định" : summary.vocabLevel())
        .append("\n- Điểm kỹ năng: ")
        .append(formatSkillCefrs(summary.skillCefrs()))
        .append("\n- Chủ đề yếu: ")
        .append(
            summary.weakTopics().isEmpty() ? "Không có" : String.join(", ", summary.weakTopics()))
        .append("\n- Từ chưa biết: ")
        .append(
            summary.unknownWords().isEmpty()
                ? "Không có"
                : String.join(
                    ", ",
                    summary.unknownWords().subList(0, Math.min(15, summary.unknownWords().size()))))
        .append("\n- Thời gian học mỗi tuần: ")
        .append(hours)
        .append(" giờ.");

    Optional<String> raw = aiClient.chat(systemPrompt, userPrompt.toString(), true);
    if (raw.isPresent()) {
      Optional<AiLearningPlanDto> parsed =
          parsePlanJson(
              raw.get(),
              summary.attemptId(),
              currentCefr,
              targetCefr,
              effectiveGoalType,
              effectiveTargetLabel,
              summary.preliminary(),
              hours,
              recommendedPackages);
      if (parsed.isPresent()) {
        return parsed.get();
      }
    }
    return fallbackPlan(
        summary,
        currentCefr,
        targetCefr,
        effectiveGoalType,
        effectiveTargetLabel,
        hours,
        recommendedPackages);
  }

  private static UUID throwMissingStudentId() {
    throw BusinessException.validation("studentId", "Cần chọn học viên");
  }

  private Optional<VocabCardDto> parseVocabJson(String rawJson, String word, String cefrLevel) {
    try {
      JsonNode node = objectMapper.readTree(stripJsonFences(rawJson));
      String meaningVi = node.path("meaningVi").asString("");
      if (meaningVi.isBlank()) {
        return Optional.empty();
      }
      List<VocabExampleDto> examples = new ArrayList<>();
      for (JsonNode ex : node.path("examples")) {
        String en = ex.path("en").asString("");
        String vi = ex.path("vi").asString("");
        if (!en.isBlank()) {
          examples.add(new VocabExampleDto(en, vi));
        }
      }
      List<String> collocations = new ArrayList<>();
      for (JsonNode c : node.path("collocations")) {
        String s = c.asString("");
        if (!s.isBlank()) collocations.add(s);
      }
      VocabQuizDto quiz = null;
      JsonNode qNode = node.path("miniQuiz");
      if (qNode.isObject() && !qNode.path("question").asString("").isBlank()) {
        List<String> opts = new ArrayList<>();
        for (JsonNode o : qNode.path("options")) {
          opts.add(o.asString(""));
        }
        if (opts.size() >= 2) {
          int idx = Math.max(0, Math.min(opts.size() - 1, qNode.path("correctIndex").asInt(0)));
          quiz = new VocabQuizDto(qNode.path("question").asString(""), opts, idx);
        }
      }
      return Optional.of(
          new VocabCardDto(
              word,
              cefrLevel,
              node.path("partOfSpeech").asString("vocabulary"),
              node.path("ipa").asString(""),
              meaningVi,
              node.path("definitionEn").asString(""),
              examples,
              collocations,
              node.path("studyTip").asString(""),
              quiz,
              aiClient.chatModelName(),
              false));
    } catch (Exception ex) {
      return Optional.empty();
    }
  }

  private VocabCardDto fallbackVocabCard(String word, String cefrLevel, String contextSentence) {
    String tip =
        contextSentence != null && !contextSentence.isBlank()
            ? "Đọc lại câu ngữ cảnh \""
                + contextSentence.trim()
                + "\" và đặt thêm 2 câu mới với \""
                + word
                + "\"."
            : "Ghi chú từ \"" + word + "\" kèm 1 câu ví dụ cá nhân và ôn lại sau 24 giờ.";
    return new VocabCardDto(
        word,
        cefrLevel,
        "vocabulary",
        "",
        "Đã xác định mức độ CEFR-J là "
            + cefrLevel
            + " (bật Ollama để xem giải thích nghĩa chi tiết).",
        "CEFR-J vocabulary item (" + cefrLevel + ").",
        List.of(
            new VocabExampleDto(
                "Try using \"" + word + "\" in a short sentence today.",
                "Hãy thử dùng từ \"" + word + "\" trong một câu ngắn hôm nay.")),
        List.of(),
        tip,
        null,
        aiClient.chatModelName(),
        true);
  }

  private Optional<AiLearningPlanDto> parsePlanJson(
      String rawJson,
      UUID attemptId,
      String currentCefr,
      String targetCefr,
      String goalType,
      String targetLabel,
      boolean preliminary,
      int hours,
      List<RecommendedPackageDto> recommendedPackages) {
    try {
      JsonNode node = objectMapper.readTree(stripJsonFences(rawJson));
      String summary = node.path("summary").asString("");
      List<PlanMilestoneDto> milestones = new ArrayList<>();
      for (JsonNode m : node.path("milestones")) {
        String title = m.path("title").asString("");
        if (title.isBlank()) continue;
        milestones.add(
            new PlanMilestoneDto(
                title,
                m.path("duration").asString("2 tuần"),
                toStringList(m.path("focusSkills")),
                toStringList(m.path("activities")),
                toStringList(m.path("vocabFocus"))));
      }
      if (summary.isBlank() || milestones.isEmpty()) {
        return Optional.empty();
      }
      return Optional.of(
          new AiLearningPlanDto(
              attemptId,
              currentCefr,
              targetCefr,
              goalType,
              targetLabel,
              preliminary,
              hours,
              summary,
              milestones,
              toStringList(node.path("studyTips")),
              recommendedPackages,
              aiClient.chatModelName(),
              false));
    } catch (Exception ex) {
      return Optional.empty();
    }
  }

  private AiLearningPlanDto fallbackPlan(
      PlacementSummary summary,
      String currentCefr,
      String targetCefr,
      String goalType,
      String targetLabel,
      int hours,
      List<RecommendedPackageDto> recommendedPackages) {
    List<PlanMilestoneDto> milestones = new ArrayList<>();
    int stage = 1;
    if (!summary.weakTopics().isEmpty()) {
      milestones.add(
          new PlanMilestoneDto(
              "Chặng " + stage++ + ": Củng cố nền tảng & chủ đề yếu",
              "Tuần 1-2",
              List.of("Ngữ pháp", "Từ vựng"),
              List.of(
                  "Ôn tập trọng tâm các chủ đề còn sai nhiều: "
                      + String.join(", ", summary.weakTopics()),
                  "Luyện tập 1-1 cùng giáo viên để sửa lỗi nền tảng ngay trong buổi học"),
              List.of()));
    }
    if (!summary.unknownWords().isEmpty()) {
      List<String> words =
          summary.unknownWords().subList(0, Math.min(10, summary.unknownWords().size()));
      milestones.add(
          new PlanMilestoneDto(
              "Chặng " + stage++ + ": Mở rộng từ vựng theo bài test",
              "Tuần 3-4",
              List.of("Từ vựng", "Đọc"),
              List.of(
                  "Tra cứu và đặt câu ví dụ cho các từ chưa biết ở trợ lý từ vựng CEFR-J",
                  "Ôn tập theo phương pháp lặp lại ngắt quãng và dùng lại khi nói 1-1"),
              words));
    }

    int steps = Math.max(1, cefrRank(targetCefr) - cefrRank(currentCefr));
    String goalPhaseTitle =
        switch (goalType == null ? "" : goalType) {
          case "IELTS" -> "Chặng " + stage++ + ": Chiến lược IELTS & kỹ năng học thuật";
          case "TOEIC" -> "Chặng " + stage++ + ": Tăng tốc Nghe - Đọc theo định dạng TOEIC";
          case "COMMUNICATION" -> "Chặng " + stage++ + ": Phản xạ giao tiếp & phát âm tự nhiên";
          case "BUSINESS" -> "Chặng " + stage++ + ": Tiếng Anh công sở, họp & email chuyên nghiệp";
          case "KIDS" -> "Chặng " + stage++ + ": Mở rộng mẫu câu & phản xạ tiếng Anh thiếu nhi";
          default -> "Chặng " + stage++ + ": Bứt phá kỹ năng hướng tới " + targetCefr;
        };
    List<String> goalFocusSkills =
        switch (goalType == null ? "" : goalType) {
          case "IELTS" -> List.of("Listening", "Reading", "Writing", "Speaking");
          case "TOEIC" -> List.of("Listening", "Reading", "Từ vựng công sở");
          case "COMMUNICATION" -> List.of("Speaking", "Listening", "Phát âm");
          case "BUSINESS" -> List.of("Speaking", "Writing", "Giao tiếp công việc");
          case "KIDS" -> List.of("Listening", "Speaking", "Từ vựng chủ đề");
          default -> List.of("Nghe", "Nói", "Đọc", "Viết");
        };
    List<String> goalActivities =
        switch (goalType == null ? "" : goalType) {
          case "IELTS" ->
              List.of(
                  "Luyện cấu trúc Task 1/Task 2 và Speaking Part 2-3 theo tiêu chí chấm điểm IELTS",
                  "Giải đề theo từng dạng bài và chữa chi tiết lỗi diễn đạt cùng giáo viên 1-1");
          case "TOEIC" ->
              List.of(
                  "Luyện kỹ thuật nghe bắt từ khóa Part 2-4 và đọc nhanh Part 5-7 dưới áp lực thời gian",
                  "Tổng hợp collocation công sở thường gặp trong đề thi TOEIC");
          case "COMMUNICATION" ->
              List.of(
                  "Nhập vai các tình huống giao tiếp đời sống/du lịch/công việc hàng tuần cùng giáo viên 1-1",
                  "Luyện shadowing 15 phút/ngày để cải thiện ngữ điệu và phản xạ nói");
          case "BUSINESS" ->
              List.of(
                  "Thực hành thuyết trình ngắn, trả lời phỏng vấn và viết email công việc chuẩn tự nhiên",
                  "Xây dựng bộ mẫu câu trao đổi trong cuộc họp và đàm phán 1-1");
          case "KIDS" ->
              List.of(
                  "Học qua hình ảnh, câu chuyện ngắn và trò chơi tương tác 1-1 để giữ hứng thú",
                  "Luyện phát âm chuẩn và phản xạ hỏi-đáp câu hoàn chỉnh mỗi buổi");
          default ->
              List.of(
                  "Duy trì " + hours + " giờ luyện tập/tuần kết hợp buổi học 1-1",
                  "Thực hành phản xạ và sửa lỗi trực tiếp với giáo viên");
        };
    milestones.add(
        new PlanMilestoneDto(
            goalPhaseTitle,
            steps >= 2 ? "Tuần 5-10" : "Tuần 5-8",
            goalFocusSkills,
            goalActivities,
            List.of()));

    if (steps >= 2) {
      milestones.add(
          new PlanMilestoneDto(
              "Chặng " + stage + ": Tổng ôn & kiểm tra đầu ra mức " + targetCefr,
              "Tuần 11-16",
              List.of("Tổng hợp 4 kỹ năng", "Thi thử"),
              List.of(
                  "Làm bài kiểm tra mô phỏng theo mục tiêu "
                      + (targetLabel != null ? targetLabel : targetCefr)
                      + " để đo độ sẵn sàng",
                  "Khắc phục các điểm còn chênh lệch giữa các kỹ năng trước khi chốt mục tiêu"),
              List.of()));
    }

    String aimDisplay =
        targetLabel != null
            ? targetLabel + " (" + targetCefr + ")"
            : goalType != null ? goalLabel(goalType) + " — " + targetCefr : targetCefr;
    String summaryText =
        "Lộ trình cá nhân hóa từ mức "
            + currentCefr
            + " hướng tới "
            + aimDisplay
            + " với nhịp học "
            + hours
            + " giờ/tuần"
            + (summary.preliminary()
                ? " (tính trên kết quả sơ bộ, sẽ cập nhật tinh chỉnh thêm sau khi giáo viên chấm xong tự luận)"
                : "")
            + ".";
    return new AiLearningPlanDto(
        summary.attemptId(),
        currentCefr,
        targetCefr,
        goalType,
        targetLabel,
        summary.preliminary(),
        hours,
        summaryText,
        milestones,
        List.of(
            "Chia đều " + hours + " giờ mỗi tuần thành các phiên 30-45 phút để giữ nhịp đều.",
            "Ghi lại từ mới gặp trong buổi học 1-1 vào trợ lý từ vựng để ôn tập.",
            "Làm lại bài đánh giá định kỳ sau mỗi 4-6 tuần để kiểm chứng tiến độ lên "
                + targetCefr
                + "."),
        recommendedPackages,
        aiClient.chatModelName(),
        true);
  }

  /**
   * Chấm điểm và gợi ý tối đa 3 gói học đang mở bán khớp nhất với khoảng cách CEFR ({@code
   * currentCefr -> targetCefr}), nhóm mục tiêu ({@code goalType}) và nhịp học hàng tuần.
   */
  private List<RecommendedPackageDto> recommendPackages(
      String currentCefr, String targetCefr, String goalType, String targetLabel, int weeklyHours) {
    List<OfferingSummary> offerings = offeringCatalogApi.listOfferings();
    if (offerings == null || offerings.isEmpty()) {
      return List.of();
    }
    int steps = Math.max(1, cefrRank(targetCefr) - cefrRank(currentCefr));
    int estimatedSessions = steps * 24;
    if ("IELTS".equals(goalType) || "TOEIC".equals(goalType)) {
      estimatedSessions = Math.max(estimatedSessions, steps == 1 ? 24 : 48);
    }

    record ScoredPackage(RecommendedPackageDto dto, int rawScore) {}
    List<ScoredPackage> scored = new ArrayList<>();

    for (OfferingSummary o : offerings) {
      String haystack =
          normalizeText(
              safe(o.courseName())
                  + " "
                  + safe(o.courseDescription())
                  + " "
                  + safe(o.packageName()));

      int aimScore = scoreAimMatch(haystack, goalType, targetLabel, currentCefr, targetCefr);
      TierChoice bestTier = chooseBestTier(o, estimatedSessions, steps, weeklyHours);

      int volumeDiff = Math.abs(bestTier.sessions - estimatedSessions);
      int volumeScore =
          Math.max(4, 30 - (int) Math.round((volumeDiff * 24.0) / Math.max(12, estimatedSessions)));
      int valueBonus =
          Math.min(12, bestTier.discountPercent)
              + (isSessionMinutesGoodForGoal(o.sessionMinutes(), goalType) ? 6 : 2);
      int rawScore = aimScore + volumeScore + valueBonus;
      int matchScore = Math.max(58, Math.min(98, rawScore));

      String fitBadge = buildFitBadge(aimScore, bestTier, goalType);
      String reason =
          buildPackageReason(
              o, bestTier, currentCefr, targetCefr, goalType, targetLabel, estimatedSessions);

      scored.add(
          new ScoredPackage(
              new RecommendedPackageDto(
                  o.packageId(),
                  o.courseName(),
                  o.packageName(),
                  o.sessions(),
                  o.sessionMinutes(),
                  o.validityDays(),
                  o.priceVnd(),
                  bestTier.months,
                  bestTier.sessions,
                  bestTier.validityDays,
                  bestTier.listPriceVnd,
                  bestTier.discountPercent,
                  bestTier.finalPriceVnd,
                  matchScore,
                  fitBadge,
                  reason,
                  o.discountTiers()),
              rawScore));
    }

    scored.sort(
        Comparator.comparingInt(ScoredPackage::rawScore)
            .reversed()
            .thenComparingLong(sp -> sp.dto().finalPriceVnd()));

    List<RecommendedPackageDto> top = new ArrayList<>();
    int limit = Math.min(3, scored.size());
    for (int i = 0; i < limit; i++) {
      RecommendedPackageDto d = scored.get(i).dto();
      if (i == 0 && !d.fitBadge().startsWith("Khớp mục tiêu")) {
        d =
            new RecommendedPackageDto(
                d.packageId(),
                d.courseName(),
                d.packageName(),
                d.sessions(),
                d.sessionMinutes(),
                d.validityDays(),
                d.priceVnd(),
                d.recommendedMonths(),
                d.recommendedSessions(),
                d.recommendedValidityDays(),
                d.listPriceVnd(),
                d.discountPercent(),
                d.finalPriceVnd(),
                d.matchScore(),
                "Đề xuất hàng đầu",
                d.reason(),
                d.discountTiers());
      }
      top.add(d);
    }
    return top;
  }

  private record TierChoice(
      int months,
      int sessions,
      int validityDays,
      long listPriceVnd,
      int discountPercent,
      long finalPriceVnd) {}

  private static TierChoice chooseBestTier(
      OfferingSummary o, int targetSessions, int cefrSteps, int weeklyHours) {
    List<TierChoice> options = new ArrayList<>();
    options.add(new TierChoice(1, o.sessions(), o.validityDays(), o.priceVnd(), 0, o.priceVnd()));
    for (OfferingSummary.DiscountTierOption t : o.discountTiers()) {
      options.add(
          new TierChoice(
              t.months(),
              t.sessions(),
              t.validityDays(),
              t.listPriceVnd(),
              t.discountPercent(),
              t.finalPriceVnd()));
    }

    int preferredMinMonths = cefrSteps >= 2 ? 3 : weeklyHours >= 6 ? 2 : 1;
    TierChoice best = options.getFirst();
    double bestScore = Double.NEGATIVE_INFINITY;
    for (TierChoice c : options) {
      double distancePenalty =
          Math.abs(c.sessions - targetSessions) / (double) Math.max(8, targetSessions);
      double undershootPenalty = c.sessions < targetSessions * 0.65 ? 0.35 : 0.0;
      double monthBonus = c.months >= preferredMinMonths ? 0.18 : 0.0;
      double discountBonus = c.discountPercent * 0.015;
      double score = 1.0 - distancePenalty - undershootPenalty + monthBonus + discountBonus;
      if (score > bestScore) {
        bestScore = score;
        best = c;
      }
    }
    return best;
  }

  private static int scoreAimMatch(
      String haystack, String goalType, String targetLabel, String currentCefr, String targetCefr) {
    int score = 26;
    if (goalType != null) {
      boolean exact =
          switch (goalType) {
            case "IELTS" -> containsAny(haystack, "ielts", "academic", "hoc thuat", "học thuật");
            case "TOEIC" -> containsAny(haystack, "toeic", "luyen thi", "luyện thi");
            case "COMMUNICATION" ->
                containsAny(
                    haystack,
                    "giao tiep",
                    "giao tiếp",
                    "communication",
                    "speaking",
                    "phan xa",
                    "phản xạ",
                    "co ban",
                    "cơ bản");
            case "BUSINESS" ->
                containsAny(
                    haystack,
                    "business",
                    "cong so",
                    "công sở",
                    "doanh nghiep",
                    "doanh nghiệp",
                    "thuong mai",
                    "thương mại",
                    "workplace");
            case "KIDS" ->
                containsAny(haystack, "kids", "tre em", "trẻ em", "thieu nhi", "thiếu nhi");
            default -> false;
          };
      if (exact) {
        score = 50;
      } else if ("KIDS".equals(goalType)
          || containsAny(haystack, "kids", "tre em", "trẻ em", "thieu nhi", "thiếu nhi")) {
        score = 12;
      } else if (containsAny(haystack, "1-1", "1 kem 1", "1 kèm 1", "tong hop", "tổng hợp")) {
        score = 32;
      } else {
        score = 24;
      }
    }
    if (targetLabel != null && !targetLabel.isBlank()) {
      String normLabel = normalizeText(targetLabel);
      if (normLabel.contains("ielts") && haystack.contains("ielts")) score += 6;
      if (normLabel.contains("toeic") && haystack.contains("toeic")) score += 6;
    }
    if (haystack.contains(currentCefr.toLowerCase(Locale.ROOT))
        || haystack.contains(targetCefr.toLowerCase(Locale.ROOT))) {
      score += 4;
    }
    return Math.min(54, score);
  }

  private static boolean isSessionMinutesGoodForGoal(int minutes, String goalType) {
    if ("IELTS".equals(goalType) || "BUSINESS".equals(goalType)) {
      return minutes >= 50;
    }
    if ("KIDS".equals(goalType)) {
      return minutes <= 50;
    }
    return minutes >= 45;
  }

  private static String buildFitBadge(int aimScore, TierChoice tier, String goalType) {
    if (aimScore >= 48 && goalType != null) {
      return "Khớp mục tiêu " + goalLabel(goalType);
    }
    if (tier.discountPercent > 0 && tier.months > 1) {
      return "Tiết kiệm " + tier.discountPercent + "% (gói " + tier.months + " tháng)";
    }
    return "Phù hợp để bắt đầu";
  }

  private static String buildPackageReason(
      OfferingSummary o,
      TierChoice tier,
      String currentCefr,
      String targetCefr,
      String goalType,
      String targetLabel,
      int estimatedSessions) {
    StringBuilder sb = new StringBuilder();
    if (tier.months > 1) {
      sb.append("Đề xuất đăng ký ")
          .append(tier.months)
          .append(" tháng (")
          .append(tier.sessions)
          .append(" buổi × ")
          .append(o.sessionMinutes())
          .append(" phút, hạn ")
          .append(tier.validityDays)
          .append(" ngày)");
      if (tier.discountPercent > 0) {
        sb.append(" — giảm ").append(tier.discountPercent).append("%");
      }
    } else {
      sb.append("Gói chuẩn ")
          .append(o.sessions())
          .append(" buổi × ")
          .append(o.sessionMinutes())
          .append(" phút (hạn ")
          .append(o.validityDays())
          .append(" ngày)");
    }
    sb.append(" cho lộ trình từ ").append(currentCefr).append(" lên ").append(targetCefr);
    if (targetLabel != null && !targetLabel.isBlank()) {
      sb.append(" (").append(targetLabel).append(")");
    } else if (goalType != null) {
      sb.append(" — ").append(goalLabel(goalType));
    }
    sb.append(", ước tính khoảng ").append(estimatedSessions).append(" buổi kèm 1-1.");
    return sb.toString();
  }

  private static String resolveGoalType(String requested, String fromAttempt, String goalNote) {
    String direct = normalizeGoalType(requested);
    if (direct != null) return direct;
    String attempt = normalizeGoalType(fromAttempt);
    if (attempt != null) return attempt;
    if (goalNote == null || goalNote.isBlank()) return null;
    String norm = normalizeText(goalNote);
    if (norm.contains("ielts")) return "IELTS";
    if (norm.contains("toeic")) return "TOEIC";
    if (containsAny(norm, "business", "công sở", "cong so", "phỏng vấn", "email"))
      return "BUSINESS";
    if (containsAny(norm, "kids", "trẻ em", "tre em", "thiếu nhi")) return "KIDS";
    if (containsAny(norm, "giao tiếp", "giao tiep", "speaking", "nói")) return "COMMUNICATION";
    return null;
  }

  private static String normalizeGoalType(String raw) {
    if (raw == null || raw.isBlank()) return null;
    String up = raw.trim().toUpperCase(Locale.ROOT);
    return switch (up) {
      case "IELTS", "TOEIC", "COMMUNICATION", "BUSINESS", "KIDS", "OTHER" -> up;
      default -> null;
    };
  }

  private static String resolveTargetCefr(
      String currentCefr, String requestedTarget, String attemptTarget, String targetLabel) {
    String candidate = parseCefrCandidate(requestedTarget);
    if (candidate == null) candidate = parseCefrCandidate(attemptTarget);
    if (candidate == null) candidate = inferCefrFromText(targetLabel);
    if (candidate == null) return nextCefr(currentCefr);

    int curRank = cefrRank(currentCefr);
    int tgtRank = cefrRank(candidate);
    if (tgtRank <= curRank && curRank < CEFR_ORDER.size() - 1) {
      return nextCefr(currentCefr);
    }
    return candidate;
  }

  private static String parseCefrCandidate(String raw) {
    if (raw == null || raw.isBlank()) return null;
    String up = raw.trim().toUpperCase(Locale.ROOT);
    return CEFR_ORDER.contains(up) && !"BELOW_A1".equals(up) ? up : null;
  }

  private static String inferCefrFromText(String text) {
    if (text == null || text.isBlank()) return null;
    String upper = text.toUpperCase(Locale.ROOT);
    Matcher cefr = CEFR_TOKEN.matcher(upper);
    if (cefr.find()) {
      return cefr.group(1);
    }
    String lower = text.toLowerCase(Locale.ROOT);
    Matcher ielts = IELTS_SCORE.matcher(lower);
    if (ielts.find()) {
      double band = Double.parseDouble(ielts.group(1));
      if (band >= 8.5) return "C2";
      if (band >= 7.0) return "C1";
      if (band >= 5.5) return "B2";
      return "B1";
    }
    Matcher toeic = TOEIC_SCORE.matcher(lower);
    if (toeic.find()) {
      int score = Integer.parseInt(toeic.group(1));
      if (score >= 945) return "C1";
      if (score >= 785) return "B2";
      if (score >= 550) return "B1";
      return "A2";
    }
    return null;
  }

  private static String normalizeCefr(String raw, String fallback) {
    if (raw == null || raw.isBlank()) return fallback;
    String up = raw.trim().toUpperCase(Locale.ROOT);
    return CEFR_ORDER.contains(up) ? up : fallback;
  }

  private static int cefrRank(String cefr) {
    int idx = CEFR_ORDER.indexOf(cefr);
    return idx < 0 ? 0 : idx;
  }

  private static String nextCefr(String current) {
    int idx = CEFR_ORDER.indexOf(current);
    if (idx < 0) return "A1";
    return CEFR_ORDER.get(Math.min(idx + 1, CEFR_ORDER.size() - 1));
  }

  private static String goalLabel(String goalType) {
    return switch (goalType) {
      case "IELTS" -> "IELTS";
      case "TOEIC" -> "TOEIC";
      case "COMMUNICATION" -> "Giao tiếp";
      case "BUSINESS" -> "Tiếng Anh công sở";
      case "KIDS" -> "Tiếng Anh thiếu nhi";
      default -> "Mục tiêu cá nhân";
    };
  }

  private static boolean containsAny(String haystack, String... needles) {
    for (String n : needles) {
      if (haystack.contains(n)) return true;
    }
    return false;
  }

  private static String normalizeText(String s) {
    return s == null ? "" : s.toLowerCase(Locale.ROOT);
  }

  private static String safe(String s) {
    return s == null ? "" : s;
  }

  private static String formatSkillCefrs(Map<String, String> skillCefrs) {
    if (skillCefrs == null || skillCefrs.isEmpty()) return "Chưa có";
    return skillCefrs.entrySet().stream()
        .map(e -> e.getKey() + "=" + e.getValue())
        .reduce((a, b) -> a + ", " + b)
        .orElse("Chưa có");
  }

  private static List<String> toStringList(JsonNode arrayNode) {
    List<String> out = new ArrayList<>();
    if (arrayNode != null && arrayNode.isArray()) {
      for (JsonNode item : arrayNode) {
        String s = item.asString("");
        if (!s.isBlank()) out.add(s);
      }
    }
    return out;
  }

  private static String stripJsonFences(String raw) {
    String trimmed = raw.trim();
    if (trimmed.startsWith("```")) {
      int firstNewline = trimmed.indexOf('\n');
      int lastFence = trimmed.lastIndexOf("```");
      if (firstNewline > 0 && lastFence > firstNewline) {
        return trimmed.substring(firstNewline + 1, lastFence).trim();
      }
    }
    return trimmed;
  }
}
