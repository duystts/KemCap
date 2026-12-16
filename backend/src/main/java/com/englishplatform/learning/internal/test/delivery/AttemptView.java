package com.englishplatform.learning.internal.test.delivery;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * {@code GET /attempts/{id}} cho chủ lượt khi lượt còn mở (FR-S16, R-12): đề cho người làm (không
 * có đáp án, NFR-SEC-03), câu đã lưu, đồng hồ server, số lần nghe, từ đã đánh dấu. {@code id} và
 * {@code attemptId} là cùng một giá trị (FE dùng {@code id}).
 */
public record AttemptView(
    UUID id,
    UUID attemptId,
    AttemptSource source,
    AttemptStatus status,
    Instant startedAt,
    Instant deadlineAt,
    Instant serverNow,
    boolean audioIssueReported,
    PaperView paper,
    List<SavedAnswer> answers,
    List<Play> plays,
    Map<UUID, List<String>> unknownWords,
    @JsonInclude(JsonInclude.Include.NON_NULL) PlacementAimView aim) {

  public record SavedAnswer(UUID questionId, List<UUID> selectedOptionIds, String textAnswer) {}

  /** Mỗi nhóm có âm thanh một dòng; {@code maxPlays} null = không giới hạn. */
  public record Play(UUID groupId, int plays, Integer maxPlays) {}
}
