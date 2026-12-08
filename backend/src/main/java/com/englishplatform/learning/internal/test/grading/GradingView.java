package com.englishplatform.learning.internal.test.grading;

import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.delivery.AttemptSource;
import com.englishplatform.learning.internal.test.delivery.AttemptStatus;
import com.englishplatform.learning.internal.test.delivery.ResultView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Lượt làm cho người chấm và giáo viên phụ trách ({@code GET /attempts/{id}} khi người gọi không
 * phải chủ lượt). Chỉ có họ tên người làm, không có email, số điện thoại, ngày sinh (NFR-PRIV-04).
 * {@code essays} có số từ (M-21) và hướng dẫn chấm (chỉ với giáo vụ, người được giao chấm); {@code
 * result} là kết quả đã chấm (null khi lượt còn mở).
 */
public record GradingView(
    UUID attemptId,
    AttemptSource source,
    UUID studentId,
    String studentName,
    String testTitle,
    Instant startedAt,
    Instant submittedAt,
    AttemptStatus status,
    UUID graderId,
    boolean audioIssueReported,
    int pendingQuestions,
    java.util.List<Essay> essays,
    ResultView result) {

  public record Essay(
      UUID questionId,
      String prompt,
      Skill skill,
      BigDecimal maxPoints,
      String rubric,
      Integer wordLimit,
      String textAnswer,
      int wordCount,
      BigDecimal points,
      String comment,
      UUID gradedBy,
      Instant gradedAt) {}

  /** Một dòng của hàng đợi chấm ({@code GET /grading/attempts}). */
  public record Item(
      UUID attemptId,
      AttemptSource source,
      UUID studentId,
      String studentName,
      String testTitle,
      Instant submittedAt,
      AttemptStatus status,
      UUID graderId,
      String graderName,
      int pendingQuestions,
      boolean audioIssueReported) {}
}
