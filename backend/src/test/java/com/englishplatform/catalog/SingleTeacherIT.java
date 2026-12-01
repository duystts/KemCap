package com.englishplatform.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.identity.Role;
import com.englishplatform.scheduling.SessionStatus;
import com.englishplatform.scheduling.internal.availability.AvailabilityRule;
import com.englishplatform.scheduling.internal.availability.AvailabilityRuleRepository;
import com.englishplatform.scheduling.internal.session.SessionRepository;
import com.englishplatform.support.ApiTestSupport;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Một học viên một giáo viên (FR-S32, FR-006 sửa 2026-11-25, R-22, NFR-REL-12): mọi ghi danh chưa
 * hủy của một học viên cùng một giáo viên; đổi giáo viên là đổi cho học viên.
 */
class SingleTeacherIT extends ApiTestSupport {

  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

  @Autowired CourseService courseService;
  @Autowired EnrollmentApi enrollmentApi;
  @Autowired AvailabilityRuleRepository rules;
  @Autowired SessionRepository sessions;
  @Autowired PlatformTransactionManager txManager;
  @Autowired JdbcTemplate jdbc;

  private UUID newPackage() {
    UUID courseId =
        courseService
            .createCourse("Khóa " + UUID.randomUUID().toString().substring(0, 8), null)
            .getId();
    return courseService
        .createPackage(courseId, new CourseService.PackageSpec("Gói", 8, 45, 90, 1_000_000))
        .getId();
  }

  private String enrollJson(UUID studentId, UUID packageId, UUID teacherId) {
    return "{\"studentId\":\""
        + studentId
        + "\",\"packageId\":\""
        + packageId
        + "\""
        + (teacherId == null ? "" : ",\"teacherId\":\"" + teacherId + "\"")
        + "}";
  }

  private UUID enroll(TestUser admin, UUID studentId, UUID teacherId) throws Exception {
    return UUID.fromString(
        read(
            call(post("/api/v1/enrollments"), admin, enrollJson(studentId, newPackage(), teacherId))
                .andExpect(status().isCreated()),
            "$.id"));
  }

  private void activate(UUID enrollmentId) {
    new TransactionTemplate(txManager)
        .executeWithoutResult(s -> enrollmentApi.activateOnFirstPayment(enrollmentId));
  }

  private void availableAllWeek(UUID teacherId) {
    for (DayOfWeek d : DayOfWeek.values()) {
      rules.save(new AvailabilityRule(teacherId, d, LocalTime.of(6, 0), LocalTime.of(22, 0)));
    }
  }

  private static Instant at(int days, int hour) {
    return LocalDate.now(VN).plusDays(days).atTime(hour, 0).atZone(VN).toInstant();
  }

  private UUID book(TestUser student, UUID enrollmentId, Instant startsAt) throws Exception {
    return UUID.fromString(
        read(
            call(
                    post("/api/v1/sessions"),
                    student,
                    "{\"enrollmentId\":\"" + enrollmentId + "\",\"startsAt\":\"" + startsAt + "\"}")
                .andExpect(status().isCreated()),
            "$.id"));
  }

  private List<UUID> teachersOf(UUID studentId) {
    return jdbc.queryForList(
        "select distinct teacher_id from enrollment where student_id = ? and status <> 'CANCELLED'",
        UUID.class,
        studentId);
  }

  @Test
  void newEnrollmentTakesTheStudentsCurrentTeacher() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacherA = user(Role.TEACHER);
    TestUser teacherB = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    enroll(admin, student.id(), teacherA.id());

    // không truyền teacherId → nhận giáo viên hiện tại
    call(post("/api/v1/enrollments"), admin, enrollJson(student.id(), newPackage(), null))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.teacherId").value(teacherA.id().toString()));
    // truyền đúng giáo viên hiện tại → được
    call(post("/api/v1/enrollments"), admin, enrollJson(student.id(), newPackage(), teacherA.id()))
        .andExpect(status().isCreated());
    // giáo viên khác → 409
    call(post("/api/v1/enrollments"), admin, enrollJson(student.id(), newPackage(), teacherB.id()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("TEACHER_MISMATCH"));

    assertThat(teachersOf(student.id())).containsExactly(teacherA.id());
  }

  /** BUG-STU-005: học viên xem tóm tắt giáo viên phụ trách hiện tại; đổi giáo viên thì đổi theo. */
  @Test
  void studentSeesCurrentTeacherSummary() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacherA = user(Role.TEACHER);
    TestUser teacherB = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    call(get("/api/v1/me/teacher"), student)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));

    call(
            put("/api/v1/teachers/" + teacherA.id() + "/profile"),
            admin,
            "{\"bio\":\"8 năm dạy IELTS\",\"specialties\":[\"IELTS\",\"GIAO_TIEP\"]}")
        .andExpect(status().isOk());
    enroll(admin, student.id(), teacherA.id());
    String nameA =
        jdbc.queryForObject(
            "select full_name from user_account where id = ?", String.class, teacherA.id());
    call(get("/api/v1/me/teacher"), student)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.teacherId").value(teacherA.id().toString()))
        .andExpect(jsonPath("$.fullName").value(nameA))
        .andExpect(jsonPath("$.bio").value("8 năm dạy IELTS"))
        .andExpect(jsonPath("$.specialties[0]").value("IELTS"))
        .andExpect(jsonPath("$.specialties[1]").value("GIAO_TIEP"))
        .andExpect(jsonPath("$.email").doesNotExist())
        .andExpect(jsonPath("$.meetingUrl").doesNotExist());

    // giáo viên chưa có hồ sơ: vẫn trả tên, bio null, specialties rỗng
    call(
            put("/api/v1/students/" + student.id() + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacherB.id() + "\",\"reason\":\"Đổi lịch\"}")
        .andExpect(status().isOk());
    call(get("/api/v1/me/teacher"), student)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.teacherId").value(teacherB.id().toString()))
        .andExpect(jsonPath("$.bio").doesNotExist())
        .andExpect(jsonPath("$.specialties.length()").value(0));
  }

  @Test
  void firstEnrollmentWithoutTeacherIsRejected() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser student = user(Role.STUDENT);
    call(post("/api/v1/enrollments"), admin, enrollJson(student.id(), newPackage(), null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void cancelledEnrollmentDoesNotBindTheTeacher() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacherA = user(Role.TEACHER);
    TestUser teacherB = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    UUID first = enroll(admin, student.id(), teacherA.id());
    call(post("/api/v1/enrollments/" + first + "/cancel"), admin, "{\"reason\":\"Nhập nhầm\"}")
        .andExpect(status().isOk());

    call(post("/api/v1/enrollments"), admin, enrollJson(student.id(), newPackage(), teacherB.id()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.teacherId").value(teacherB.id().toString()));
  }

  @Test
  void changingTeacherPerStudentMovesEveryNonCancelledEnrollment() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacherA = user(Role.TEACHER);
    TestUser teacherB = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    availableAllWeek(teacherA.id());
    UUID first = enroll(admin, student.id(), teacherA.id());
    UUID second = enroll(admin, student.id(), null);
    UUID cancelled = enroll(admin, student.id(), null);
    call(post("/api/v1/enrollments/" + cancelled + "/cancel"), admin, "{}")
        .andExpect(status().isOk());
    activate(first);
    UUID future = book(student, first, at(3, 10));

    // thiếu lý do khi đã có giáo viên → 400
    call(
            put("/api/v1/students/" + student.id() + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacherB.id() + "\"}")
        .andExpect(status().isBadRequest());

    call(
            put("/api/v1/students/" + student.id() + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacherB.id() + "\",\"reason\":\"GV nghỉ dài hạn\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.studentId").value(student.id().toString()))
        .andExpect(jsonPath("$.teacherId").value(teacherB.id().toString()))
        .andExpect(jsonPath("$.enrollments.length()").value(2));

    assertThat(enrollmentApi.get(first).teacherId()).isEqualTo(teacherB.id());
    assertThat(enrollmentApi.get(second).teacherId()).isEqualTo(teacherB.id());
    // ghi danh đã hủy giữ nguyên giáo viên cũ
    assertThat(enrollmentApi.get(cancelled).teacherId()).isEqualTo(teacherA.id());
    for (UUID id : List.of(first, second)) {
      call(get("/api/v1/enrollments/" + id + "/teacher-history"), admin)
          .andExpect(jsonPath("$.length()").value(2))
          .andExpect(jsonPath("$[1].fromTeacherId").value(teacherA.id().toString()))
          .andExpect(jsonPath("$[1].toTeacherId").value(teacherB.id().toString()))
          .andExpect(jsonPath("$[1].reason").value("GV nghỉ dài hạn"));
    }
    await()
        .atMost(Duration.ofSeconds(10))
        .until(
            () -> sessions.findById(future).orElseThrow().getStatus(),
            s -> s == SessionStatus.CANCELLED_SYSTEM);
    assertThat(teachersOf(student.id())).containsExactly(teacherB.id());

    // đổi sang đúng giáo viên hiện tại → 400
    call(
            put("/api/v1/students/" + student.id() + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacherB.id() + "\",\"reason\":\"Lặp\"}")
        .andExpect(status().isBadRequest());
  }

  @Test
  void legacyPerEnrollmentChangeAppliesToTheWholeStudent() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacherA = user(Role.TEACHER);
    TestUser teacherB = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    UUID first = enroll(admin, student.id(), teacherA.id());
    UUID second = enroll(admin, student.id(), null);

    call(
            put("/api/v1/enrollments/" + first + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacherB.id() + "\",\"reason\":\"Đổi lịch làm\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(first.toString()))
        .andExpect(jsonPath("$.teacherId").value(teacherB.id().toString()));

    assertThat(enrollmentApi.get(second).teacherId()).isEqualTo(teacherB.id());
  }

  @Test
  void studentWithoutEnrollmentsHasNothingToReassign() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    call(
            put("/api/v1/students/" + student.id() + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacher.id() + "\",\"reason\":\"Phân công\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
  }

  @Test
  void concurrentFirstEnrollmentsCannotGiveTheStudentTwoTeachers() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacherA = user(Role.TEACHER);
    TestUser teacherB = user(Role.TEACHER);
    for (int round = 0; round < 5; round++) {
      TestUser student = user(Role.STUDENT);
      List<String> bodies =
          List.of(
              enrollJson(student.id(), newPackage(), teacherA.id()),
              enrollJson(student.id(), newPackage(), teacherB.id()));
      CountDownLatch start = new CountDownLatch(1);
      ExecutorService pool = Executors.newFixedThreadPool(2);
      List<Future<Integer>> results = new ArrayList<>();
      try {
        for (String body : bodies) {
          results.add(
              pool.submit(
                  () -> {
                    start.await();
                    return call(post("/api/v1/enrollments"), admin, body)
                        .andReturn()
                        .getResponse()
                        .getStatus();
                  }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : results) {
          statuses.add(f.get(60, TimeUnit.SECONDS));
        }
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
      } finally {
        pool.shutdownNow();
      }
      assertThat(teachersOf(student.id())).hasSize(1);
    }
  }

  @Test
  void concurrentEnrollmentAndTeacherChangeKeepOneTeacher() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacherA = user(Role.TEACHER);
    TestUser teacherB = user(Role.TEACHER);
    for (int round = 0; round < 5; round++) {
      TestUser student = user(Role.STUDENT);
      enroll(admin, student.id(), teacherA.id());
      String enrollBody = enrollJson(student.id(), newPackage(), null);
      String changeBody = "{\"teacherId\":\"" + teacherB.id() + "\",\"reason\":\"Đổi\"}";
      CountDownLatch start = new CountDownLatch(1);
      ExecutorService pool = Executors.newFixedThreadPool(2);
      try {
        Future<Integer> created =
            pool.submit(
                () -> {
                  start.await();
                  return call(post("/api/v1/enrollments"), admin, enrollBody)
                      .andReturn()
                      .getResponse()
                      .getStatus();
                });
        Future<Integer> changed =
            pool.submit(
                () -> {
                  start.await();
                  return call(
                          put("/api/v1/students/" + student.id() + "/teacher"), admin, changeBody)
                      .andReturn()
                      .getResponse()
                      .getStatus();
                });
        start.countDown();
        assertThat(created.get(60, TimeUnit.SECONDS)).isEqualTo(201);
        assertThat(changed.get(60, TimeUnit.SECONDS)).isEqualTo(200);
      } finally {
        pool.shutdownNow();
      }
      assertThat(teachersOf(student.id())).containsExactly(teacherB.id());
    }
  }
}
