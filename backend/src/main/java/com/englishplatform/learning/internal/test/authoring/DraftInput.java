package com.englishplatform.learning.internal.test.authoring;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Thân {@code PUT /tests/{id}/draft}: cả bản nháp, thứ tự theo vị trí trong mảng. Các trường {@code
 * id} do client gửi lại bị bỏ qua (mỗi lần lưu sinh cây mới).
 */
public record DraftInput(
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
      List<OptionInput> options) {}

  public record OptionInput(UUID id, String text, Boolean correct) {}
}
