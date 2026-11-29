package com.englishplatform.learning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.enrollment.EnrollmentService;
import com.englishplatform.identity.Role;
import com.englishplatform.support.PlacementDrafts;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Dựng cặp giáo viên – học viên được phân công, bài Dạy học đã xuất bản và lần giao qua API thật
 * cho IT của U8 (FR-S25, FR-S26).
 */
abstract class AssignmentTestSupport extends AttemptTestSupport {

  @Autowired CourseService courseService;
  @Autowired EnrollmentService enrollmentService;
  @Autowired EnrollmentApi enrollmentApi;
  @Autowired PlatformTransactionManager txManager;

  /** Giáo viên {@code teacher} phụ trách {@code student} (ghi danh đã kích hoạt). */
  record Pair(TestUser admin, TestUser teacher, TestUser student) {}

  Pair pair() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    enroll(admin, teacher, student);
    return new Pair(admin, teacher, student);
  }

  void enroll(TestUser admin, TestUser teacher, TestUser student) {
    UUID courseId =
        courseService
            .createCourse("Khóa " + UUID.randomUUID().toString().substring(0, 8), null)
            .getId();
    CoursePackage pkg =
        courseService.createPackage(
            courseId, new CourseService.PackageSpec("Gói", 12, 45, 90, 1_000_000));
    UUID enrollment =
        enrollmentService.create(student.id(), pkg.getId(), teacher.id(), null, admin.id()).getId();
    new TransactionTemplate(txManager)
        .executeWithoutResult(s -> enrollmentApi.activateOnFirstPayment(enrollment));
  }

  /**
   * Bài đã xuất bản của {@code owner}: câu một đáp án (1 điểm, có giải thích), nhiều đáp án (2),
   * đọc hiểu (1), tùy chọn tự luận 5 điểm; thời gian làm bài 30 phút.
   */
  UUID publishedTest(TestUser owner, String purpose, boolean essay) throws Exception {
    UUID testId = createTest(owner, purpose);
    saveDraft(
        owner,
        testId,
        PlacementDrafts.draft(PlacementDrafts.ensureTopic(supportJdbc), null, essay, 30));
    publish(owner, testId);
    return testId;
  }

  ResultActions assign(
      TestUser as, UUID testId, UUID studentId, String dueAt, boolean revealAnswers)
      throws Exception {
    return call(
        post("/api/v1/test-assignments"),
        as,
        "{\"testId\":\""
            + testId
            + "\",\"studentId\":\""
            + studentId
            + "\""
            + (dueAt == null ? "" : ",\"dueAt\":\"" + dueAt + "\"")
            + ",\"revealAnswers\":"
            + revealAnswers
            + "}");
  }

  UUID assigned(TestUser as, UUID testId, UUID studentId, String dueAt, boolean reveal)
      throws Exception {
    return UUID.fromString(
        read(assign(as, testId, studentId, dueAt, reveal).andExpect(status().isCreated()), "$.id"));
  }

  ResultActions startAssigned(TestUser student, UUID assignmentId) throws Exception {
    return call(post("/api/v1/test-assignments/" + assignmentId + "/attempts"), student);
  }

  UUID started(TestUser student, UUID assignmentId) throws Exception {
    return UUID.fromString(
        read(startAssigned(student, assignmentId).andExpect(status().is2xxSuccessful()), "$.id"));
  }
}
