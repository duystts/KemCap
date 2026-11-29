package com.englishplatform.learning.internal.test;

import com.englishplatform.identity.StudentAnonymized;
import com.englishplatform.learning.internal.test.assignment.TestAssignmentRepository;
import com.englishplatform.learning.internal.test.delivery.AttemptUnknownWordRepository;
import com.englishplatform.learning.internal.test.delivery.TestAnswerRepository;
import com.englishplatform.learning.internal.test.delivery.TestAttemptRepository;
import java.time.Clock;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Ẩn danh hóa bài làm (FR-S28, data-model "Ẩn danh hóa", NFR-PRIV-02, NFR-PRIV-07): xóa câu trả lời
 * (văn bản, lựa chọn), nhận xét chấm và từ đã đánh dấu; bỏ cờ báo lỗi âm thanh. Giữ điểm, kết quả
 * kỹ năng và chẩn đoán ở dạng không định danh; hủy các lần giao chưa có lượt làm (U8). Cập nhật
 * hàng loạt, chạy lại không đổi gì.
 */
@Component
class TestAnonymizationListener {

  private final TestAnswerRepository answers;
  private final TestAttemptRepository attempts;
  private final AttemptUnknownWordRepository unknownWords;
  private final TestAssignmentRepository assignments;
  private final Clock clock;

  TestAnonymizationListener(
      TestAnswerRepository answers,
      TestAttemptRepository attempts,
      AttemptUnknownWordRepository unknownWords,
      TestAssignmentRepository assignments,
      Clock clock) {
    this.answers = answers;
    this.attempts = attempts;
    this.unknownWords = unknownWords;
    this.assignments = assignments;
    this.clock = clock;
  }

  @ApplicationModuleListener
  void on(StudentAnonymized event) {
    answers.anonymize(event.studentId());
    attempts.anonymize(event.studentId());
    unknownWords.deleteByStudent(event.studentId());
    assignments.cancelOpenOf(event.studentId(), clock.instant());
  }
}
