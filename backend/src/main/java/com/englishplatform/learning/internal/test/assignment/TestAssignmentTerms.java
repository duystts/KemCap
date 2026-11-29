package com.englishplatform.learning.internal.test.assignment;

import com.englishplatform.learning.internal.test.authoring.TestPurpose;
import com.englishplatform.learning.internal.test.delivery.AssignmentTerms;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Hạn làm, cờ cho xem đáp án và cờ ẩn điểm từng câu trắc nghiệm (mục đích hiện tại của bài khác
 * {@code TEACHING}, review U8 F1) của lần giao, cho lượt làm nguồn {@code ASSIGNMENT}.
 */
@Component
class TestAssignmentTerms implements AssignmentTerms {

  private final TestAssignmentRepository assignments;

  TestAssignmentTerms(TestAssignmentRepository assignments) {
    this.assignments = assignments;
  }

  @Override
  public Optional<Terms> of(UUID assignmentId) {
    return assignments.findWithPurpose(assignmentId).stream()
        .findFirst()
        .map(
            row -> {
              TestAssignment a = (TestAssignment) row[0];
              TestPurpose purpose = (TestPurpose) row[1];
              return new Terms(a.getDueAt(), a.isRevealAnswers(), purpose != TestPurpose.TEACHING);
            });
  }
}
