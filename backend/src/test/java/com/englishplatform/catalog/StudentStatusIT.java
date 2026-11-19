package com.englishplatform.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.enrollment.EnrollmentService;
import com.englishplatform.identity.Role;
import com.englishplatform.support.ApiTestSupport;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * {@code GET /me/student-status} (002 R-01, spec M-1): học viên tiềm năng = chưa có ghi danh nào
 * từng được kích hoạt; học viên tiềm năng không đặt lịch được (quickstart bước 6).
 */
class StudentStatusIT extends ApiTestSupport {

  @Autowired CourseService courseService;
  @Autowired EnrollmentService enrollmentService;
  @Autowired EnrollmentApi enrollmentApi;
  @Autowired PlatformTransactionManager txManager;

  private UUID enrollment(TestUser student, TestUser teacher, TestUser admin) {
    UUID courseId =
        courseService
            .createCourse("Khóa " + UUID.randomUUID().toString().substring(0, 8), null)
            .getId();
    UUID packageId =
        courseService
            .createPackage(courseId, new CourseService.PackageSpec("Gói", 12, 45, 90, 1_000_000))
            .getId();
    return enrollmentService
        .create(student.id(), packageId, teacher.id(), null, admin.id())
        .getId();
  }

  private ResultActions studentStatus(TestUser student) throws Exception {
    return call(get("/api/v1/me/student-status"), student).andExpect(status().isOk());
  }

  @Test
  void studentWithoutEnrollmentIsProspect() throws Exception {
    TestUser prospect = createProspect();
    studentStatus(prospect)
        .andExpect(jsonPath("$.prospect").value(true))
        .andExpect(jsonPath("$.pendingSelfEnrollmentId").doesNotExist());
  }

  @Test
  void pendingOrCancelledNeverActivatedEnrollmentKeepsProspect() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser student = createProspect();

    UUID pending = enrollment(student, teacher, admin);
    studentStatus(student).andExpect(jsonPath("$.prospect").value(true));

    enrollmentService.cancel(pending, "Đổi ý", admin.id());
    studentStatus(student).andExpect(jsonPath("$.prospect").value(true));
  }

  @Test
  void activatedEnrollmentEndsProspect() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser student = createProspect();
    UUID id = enrollment(student, teacher, admin);

    new TransactionTemplate(txManager)
        .executeWithoutResult(s -> enrollmentApi.activateOnFirstPayment(id));

    studentStatus(student).andExpect(jsonPath("$.prospect").value(false));
  }

  @Test
  void prospectCannotBookASession() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser student = createProspect();
    UUID pending = enrollment(student, teacher, admin);

    call(
            post("/api/v1/sessions"),
            student,
            "{\"enrollmentId\":\""
                + pending
                + "\",\"startsAt\":\""
                + Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS)
                + "\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ENROLLMENT_NOT_ACTIVE"));
  }

  @Test
  void onlyStudentsHaveAStudentStatus() throws Exception {
    for (Role role : new Role[] {Role.ADMIN, Role.TEACHER}) {
      call(get("/api/v1/me/student-status"), user(role)).andExpect(status().isForbidden());
    }
  }
}
