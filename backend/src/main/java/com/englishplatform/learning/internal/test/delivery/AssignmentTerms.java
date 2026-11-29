package com.englishplatform.learning.internal.test.delivery;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Điều kiện của lần giao mà lượt làm nguồn {@code ASSIGNMENT} cần (U8): hạn làm để đánh dấu trễ, cờ
 * cho xem đáp án, cờ ẩn điểm từng câu trắc nghiệm. Gói {@code assignment} cài đặt; delivery không
 * phụ thuộc ngược vào gói đó.
 */
public interface AssignmentTerms {

  /**
   * @param hideObjectivePoints bài có mục đích khác Dạy học (Cả hai): không trả điểm từng câu trắc
   *     nghiệm cho lượt làm, vì biết câu nào đúng là suy ra đáp án (M-2, SC-S05, review U8 F1)
   */
  record Terms(Instant dueAt, boolean revealAnswers, boolean hideObjectivePoints) {}

  Optional<Terms> of(UUID assignmentId);
}
