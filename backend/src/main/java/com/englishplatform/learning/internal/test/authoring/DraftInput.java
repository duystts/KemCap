package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.learning.internal.test.scoring.CefrLevel;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Thân {@code PUT /tests/{id}/draft}: cả bản nháp, thứ tự theo vị trí trong mảng. Các trường {@code
 * id} do client gửi lại bị bỏ qua (mỗi lần lưu sinh cây mới). {@code title} bắt buộc, đổi tên bài
 * ngay (tên thuộc bài, không theo phiên bản; T246).
 */
public record DraftInput(
    String title,
    String description,
    Integer durationMinutes,
    List<Integer> cefrBands,
    Boolean shuffleOptions,
    List<GroupInput> groups) {

  public record GroupInput(
      UUID id,
      GroupKind kind,
      String passage,
      UUID audioAssetId,
      Integer maxPlays,
      List<QuestionInput> questions) {}

  public record QuestionInput(
      UUID id,
      QuestionType type,
      String prompt,
      Skill skill,
      BigDecimal points,
      String explanation,
      String rubric,
      Integer wordLimit,
      List<OptionInput> options,
      CefrLevel level,
      Knowledge knowledge,
      List<UUID> topicIds) {

    /** Câu chưa gán nhãn chẩn đoán (giữ tương thích cho code tạo câu cũ). */
    public QuestionInput(
        UUID id,
        QuestionType type,
        String prompt,
        Skill skill,
        BigDecimal points,
        String explanation,
        String rubric,
        Integer wordLimit,
        List<OptionInput> options) {
      this(
          id,
          type,
          prompt,
          skill,
          points,
          explanation,
          rubric,
          wordLimit,
          options,
          null,
          null,
          List.of());
    }

    /** Bản sao gán nhãn chẩn đoán (FR-S29). */
    public QuestionInput withLabels(CefrLevel level, Knowledge knowledge, List<UUID> topicIds) {
      return new QuestionInput(
          id,
          type,
          prompt,
          skill,
          points,
          explanation,
          rubric,
          wordLimit,
          options,
          level,
          knowledge,
          topicIds);
    }
  }

  public record OptionInput(UUID id, String text, Boolean correct) {}
}
