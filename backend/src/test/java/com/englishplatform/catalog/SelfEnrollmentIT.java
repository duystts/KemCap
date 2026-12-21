package com.englishplatform.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.catalog.internal.course.CatalogItemStatus;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.identity.Role;
import com.englishplatform.scheduling.internal.availability.AvailabilityRule;
import com.englishplatform.scheduling.internal.availability.AvailabilityRuleRepository;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import com.englishplatform.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tự đăng ký gói mở bán và tự hủy (002 FR-S22–S24, FR-S32, S-US4.3–S-US4.7, quickstart bước 12–14):
 * chỉ gói mở bán, tối đa một ghi danh tự đăng ký đang chờ, giáo viên hiện tại hoặc trống, chặn
 * thanh toán khi chưa có giáo viên, giáo vụ được báo trong ≤ 5 s (NFR-REL-07, PERF-05).
 */
class SelfEnrollmentIT extends ApiTestSupport {

  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final long PRICE = 2_400_000;

  @Autowired CourseService courseService;
  @Autowired EnrollmentApi enrollmentApi;
  @Autowired AvailabilityRuleRepository rules;
  @Autowired JdbcTemplate jdbc;
  @Autowired PlatformTransactionManager txManager;

  @Value("${app.enrollment.payment-instructions}")
  String paymentInstructions;

  private UUID newPackage(boolean open, CatalogItemStatus status) {
    UUID courseId =
        courseService
            .createCourse("Khóa " + UUID.randomUUID().toString().substring(0, 8), null)
            .getId();
    CourseService.PackageSpec spec = new CourseService.PackageSpec("Gói 8", 8, 45, 60, PRICE);
    UUID id = courseService.createPackage(courseId, spec).getId();
    courseService.updatePackage(id, spec, status, open);
    return id;
  }

  private UUID openPackage() {
    return newPackage(true, CatalogItemStatus.ACTIVE);
  }

  private org.springframework.test.web.servlet.ResultActions selfEnroll(
      TestUser student, UUID packageId) throws Exception {
    return call(post("/api/v1/me/enrollments"), student, "{\"packageId\":\"" + packageId + "\"}");
  }

  private UUID selfEnrolled(TestUser student) throws Exception {
    return UUID.fromString(
        read(selfEnroll(student, openPackage()).andExpect(status().isCreated()), "$.id"));
  }

  private void availableAllWeek(UUID teacherId) {
    for (DayOfWeek d : DayOfWeek.values()) {
      rules.save(new AvailabilityRule(teacherId, d, LocalTime.of(6, 0), LocalTime.of(22, 0)));
    }
  }

  private static Instant at(int days, int hour) {
    return LocalDate.now(VN).plusDays(days).atTime(hour, 0).atZone(VN).toInstant();
  }

  private String payment(long amount) {
    return "{\"amountVnd\":"
        + amount
        + ",\"paidAt\":\""
        + LocalDate.now(VN)
        + "\",\"method\":\"CASH\"}";
  }

  private long count(String sql, Object... args) {
    return jdbc.queryForObject(sql, Long.class, args);
  }

  @Test
  void offeringsListOnlyActiveOpenPackages() throws Exception {
    TestUser prospect = createProspect();
    UUID open = openPackage();
    UUID closed = newPackage(false, CatalogItemStatus.ACTIVE);
    UUID inactive = newPackage(true, CatalogItemStatus.INACTIVE);

    String body =
        call(get("/api/v1/offerings"), prospect)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<String> ids = JsonPath.read(body, "$[*].packageId");
    assertThat(ids)
        .contains(open.toString())
        .doesNotContain(closed.toString(), inactive.toString());
    List<Object> row = JsonPath.read(body, "$[?(@.packageId == '" + open + "')]");
    assertThat(row).hasSize(1);
    assertThat(JsonPath.<List<Integer>>read(body, "$[?(@.packageId == '" + open + "')].sessions"))
        .containsExactly(8);
    assertThat(JsonPath.<List<Integer>>read(body, "$[?(@.packageId == '" + open + "')].priceVnd"))
        .containsExactly((int) PRICE);
    assertThat(
            JsonPath.<List<String>>read(body, "$[?(@.packageId == '" + open + "')].courseName")
                .getFirst())
        .startsWith("Khóa ");

    // gọi thẳng API với gói không mở bán / ngừng → 422
    selfEnroll(prospect, closed)
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("PACKAGE_NOT_OPEN"));
    selfEnroll(prospect, inactive)
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("PACKAGE_NOT_OPEN"));
    selfEnroll(prospect, UUID.randomUUID())
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("PACKAGE_NOT_OPEN"));
  }

  @Test
  void paymentInstructionsComeFromConfiguration() throws Exception {
    call(get("/api/v1/offerings/payment-instructions"), createProspect())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.text").value(paymentInstructions));
    assertThat(paymentInstructions).isNotBlank();
  }

  @Test
  void selfEnrollmentIsPendingWithoutTeacherAndOpensReceivable() throws Exception {
    TestUser prospect = createProspect();
    TestUser admin = user(Role.ADMIN);
    UUID pkg = openPackage();
    String body =
        selfEnroll(prospect, pkg)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
            .andExpect(jsonPath("$.teacherId").doesNotExist())
            .andExpect(jsonPath("$.source").value("SELF"))
            .andExpect(jsonPath("$.priceVnd").value(PRICE))
            .andExpect(jsonPath("$.packageId").value(pkg.toString()))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
    assertThat(count("select count(*) from receivable where enrollment_id = ?", id)).isOne();
    assertThat(count("select amount_due_vnd from receivable where enrollment_id = ?", id))
        .isEqualTo(PRICE);

    // giá gói đổi sau đó không đổi học phí của ghi danh
    courseService.updatePackage(
        pkg,
        new CourseService.PackageSpec("Gói 8", 8, 45, 60, 9_000_000),
        CatalogItemStatus.ACTIVE,
        null);
    assertThat(count("select price_vnd from enrollment where id = ?", id)).isEqualTo(PRICE);

    call(get("/api/v1/me/student-status"), prospect)
        .andExpect(jsonPath("$.prospect").value(true))
        .andExpect(jsonPath("$.pendingSelfEnrollmentId").value(id.toString()));

    // giáo vụ lọc ghi danh tự đăng ký chưa có giáo viên
    String list =
        call(get("/api/v1/enrollments?source=SELF&teacherMissing=true"), admin)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(JsonPath.<List<String>>read(list, "$[*].id")).contains(id.toString());
    assertThat(JsonPath.<List<String>>read(list, "$[*].source")).containsOnly("SELF");
    assertThat(JsonPath.<List<Object>>read(list, "$[*].teacherId")).containsOnlyNulls();

    // giáo vụ được báo trong ≤ 5 s (NFR-REL-07, PERF-05); học viên nhận hướng dẫn thanh toán
    await()
        .atMost(Duration.ofSeconds(5))
        .until(
            () ->
                count(
                        "select count(*) from notification where user_id = ? and type = ?",
                        admin.id(),
                        "SELF_ENROLLMENT_CREATED")
                    == 1);
    await()
        .atMost(Duration.ofSeconds(5))
        .until(
            () ->
                count(
                        "select count(*) from notification where user_id = ? and type = ?",
                        prospect.id(),
                        "SELF_ENROLLMENT_CREATED")
                    == 1);
  }

  @Test
  void onlyOnePendingSelfEnrollmentPerStudent() throws Exception {
    TestUser prospect = createProspect();
    selfEnrolled(prospect);
    selfEnroll(prospect, openPackage())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SELF_ENROLLMENT_PENDING_EXISTS"));
  }

  @Test
  void concurrentSelfEnrollmentsCreateOnlyOne() throws Exception {
    for (int round = 0; round < 3; round++) {
      TestUser prospect = createProspect();
      UUID a = openPackage();
      UUID b = openPackage();
      CountDownLatch start = new CountDownLatch(1);
      ExecutorService pool = Executors.newFixedThreadPool(2);
      List<Future<Integer>> results = new ArrayList<>();
      try {
        for (UUID pkg : List.of(a, b)) {
          results.add(
              pool.submit(
                  () -> {
                    start.await();
                    return selfEnroll(prospect, pkg).andReturn().getResponse().getStatus();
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
      assertThat(
              count(
                  "select count(*) from enrollment where student_id = ? and source = 'SELF'",
                  prospect.id()))
          .isOne();
    }
  }

  @Test
  void studentCancelsOwnPendingSelfEnrollmentAndCanEnrollAgain() throws Exception {
    TestUser prospect = createProspect();
    TestUser other = createProspect();
    TestUser admin = user(Role.ADMIN);
    UUID id = selfEnrolled(prospect);

    // ghi danh của người khác → 404
    call(post("/api/v1/me/enrollments/" + id + "/cancel"), other).andExpect(status().isNotFound());

    call(post("/api/v1/me/enrollments/" + id + "/cancel"), prospect)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));
    assertThat(enrollmentApi.findCancelledIds()).contains(id);
    // bị loại khỏi tổng công nợ
    String receivables =
        call(get("/api/v1/receivables?hasDebt=true"), admin)
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(JsonPath.<List<String>>read(receivables, "$[*].enrollmentId"))
        .doesNotContain(id.toString());
    String all =
        call(get("/api/v1/receivables"), admin).andReturn().getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(all, "$[?(@.enrollmentId == '" + id + "')].source"))
        .containsExactly("SELF");

    call(get("/api/v1/me/student-status"), prospect)
        .andExpect(jsonPath("$.prospect").value(true))
        .andExpect(jsonPath("$.pendingSelfEnrollmentId").doesNotExist());
    // hủy lần hai → 409
    call(post("/api/v1/me/enrollments/" + id + "/cancel"), prospect)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ENROLLMENT_NOT_CANCELLABLE"));
    await()
        .atMost(Duration.ofSeconds(5))
        .until(
            () ->
                count(
                        "select count(*) from notification where user_id = ? and type = ?",
                        admin.id(),
                        "SELF_ENROLLMENT_CANCELLED")
                    == 1);

    // đăng ký lại được
    selfEnrolled(prospect);
  }

  @Test
  void adminCreatedEnrollmentCannotBeSelfCancelled() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    UUID pkg = openPackage();
    UUID id =
        UUID.fromString(
            read(
                call(
                        post("/api/v1/enrollments"),
                        admin,
                        "{\"studentId\":\""
                            + student.id()
                            + "\",\"packageId\":\""
                            + pkg
                            + "\",\"teacherId\":\""
                            + teacher.id()
                            + "\"}")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.source").value("ADMIN")),
                "$.id"));
    call(post("/api/v1/me/enrollments/" + id + "/cancel"), student)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ENROLLMENT_NOT_CANCELLABLE"));
  }

  /** T237, FR-S32: học viên đã có giáo viên → ghi danh tự đăng ký nhận giáo viên đó. */
  @Test
  void selfEnrollmentTakesTheStudentsCurrentTeacher() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    call(
            post("/api/v1/enrollments"),
            admin,
            "{\"studentId\":\""
                + student.id()
                + "\",\"packageId\":\""
                + openPackage()
                + "\",\"teacherId\":\""
                + teacher.id()
                + "\"}")
        .andExpect(status().isCreated());

    selfEnroll(student, openPackage())
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.teacherId").value(teacher.id().toString()))
        .andExpect(jsonPath("$.source").value("SELF"));
  }

  /**
   * S-US4.6, quickstart bước 13: chưa có giáo viên thì không ghi nhận được thanh toán (rollback cả
   * khoản thu), không đặt lịch được; phân công lần đầu theo học viên ({@code from = NULL}) rồi
   * thanh toán → {@code ACTIVE}, hết là học viên tiềm năng, đặt lịch được.
   */
  @Test
  void firstAssignmentThenPaymentActivatesSelfEnrollment() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser prospect = createProspect();
    availableAllWeek(teacher.id());
    UUID id = selfEnrolled(prospect);

    call(post("/api/v1/enrollments/" + id + "/payments"), admin, payment(1_000_000))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ENROLLMENT_TEACHER_REQUIRED"));
    assertThat(count("select count(*) from payment where enrollment_id = ?", id)).isZero();
    assertThat(count("select amount_paid_vnd from receivable where enrollment_id = ?", id))
        .isZero();
    call(
            post("/api/v1/sessions"),
            prospect,
            "{\"enrollmentId\":\"" + id + "\",\"startsAt\":\"" + at(3, 10) + "\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ENROLLMENT_NOT_ACTIVE"));

    // phân công lần đầu theo học viên: không cần lý do
    call(
            put("/api/v1/students/" + prospect.id() + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacher.id() + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.teacherId").value(teacher.id().toString()));
    call(get("/api/v1/enrollments/" + id + "/teacher-history"), admin)
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].fromTeacherId").doesNotExist())
        .andExpect(jsonPath("$[0].toTeacherId").value(teacher.id().toString()));
    assertThat(
            count(
                "select count(*) from teacher_assignment_history"
                    + " where enrollment_id = ? and from_teacher_id is null",
                id))
        .isOne();

    call(post("/api/v1/enrollments/" + id + "/payments"), admin, payment(1_000_000))
        .andExpect(status().isCreated());
    assertThat(enrollmentApi.get(id).status()).isEqualTo(EnrollmentStatus.ACTIVE);
    call(get("/api/v1/me/student-status"), prospect)
        .andExpect(jsonPath("$.prospect").value(false))
        .andExpect(jsonPath("$.pendingSelfEnrollmentId").doesNotExist());
    call(
            post("/api/v1/sessions"),
            prospect,
            "{\"enrollmentId\":\"" + id + "\",\"startsAt\":\"" + at(3, 10) + "\"}")
        .andExpect(status().isCreated());
    // giáo viên thấy học viên trong danh sách của mình (S-US4.6 #1)
    assertThat(enrollmentApi.findAssignedStudentIds(teacher.id())).contains(prospect.id());
  }

  /** Đường cũ {@code PUT /enrollments/{id}/teacher}: phân công lần đầu không cần lý do. */
  @Test
  void legacyPerEnrollmentFirstAssignmentNeedsNoReason() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser prospect = createProspect();
    UUID id = selfEnrolled(prospect);
    call(
            put("/api/v1/enrollments/" + id + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacher.id() + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.teacherId").value(teacher.id().toString()));
  }

  /**
   * R-22: giáo vụ tạo ghi danh cho học viên đang có ghi danh tự đăng ký chưa có giáo viên → ghi
   * danh tự đăng ký nhận cùng giáo viên (mọi ghi danh chưa hủy một giáo viên).
   */
  @Test
  void adminEnrollmentAssignsTheTeacherToPendingSelfEnrollment() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser prospect = createProspect();
    UUID self = selfEnrolled(prospect);
    call(
            post("/api/v1/enrollments"),
            admin,
            "{\"studentId\":\""
                + prospect.id()
                + "\",\"packageId\":\""
                + openPackage()
                + "\",\"teacherId\":\""
                + teacher.id()
                + "\"}")
        .andExpect(status().isCreated());
    assertThat(enrollmentApi.get(self).teacherId()).isEqualTo(teacher.id());
    assertThat(
            jdbc.queryForList(
                "select distinct teacher_id from enrollment"
                    + " where student_id = ? and status <> 'CANCELLED'",
                UUID.class,
                prospect.id()))
        .containsExactly(teacher.id());
  }

  /**
   * Review U7 F1: học viên tự hủy đã commit, giáo vụ ghi thanh toán sau → 409, không có khoản thu
   * nào được lưu; gọi thẳng {@code activateOnFirstPayment} trên ghi danh đã hủy cũng bị từ chối.
   */
  @Test
  void paymentAfterSelfCancelIsRejectedWithoutPaymentRow() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser prospect = createProspect();
    UUID id = selfEnrolled(prospect);
    call(
            put("/api/v1/students/" + prospect.id() + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacher.id() + "\"}")
        .andExpect(status().isOk());
    call(post("/api/v1/me/enrollments/" + id + "/cancel"), prospect).andExpect(status().isOk());

    call(post("/api/v1/enrollments/" + id + "/payments"), admin, payment(1_000_000))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ENROLLMENT_NOT_ACTIVE"));
    assertThat(count("select count(*) from payment where enrollment_id = ?", id)).isZero();
    assertThat(count("select amount_paid_vnd from receivable where enrollment_id = ?", id))
        .isZero();
    assertThatThrownBy(
            () ->
                new TransactionTemplate(txManager)
                    .executeWithoutResult(s -> enrollmentApi.activateOnFirstPayment(id)))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.code()).isEqualTo(ErrorCode.ENROLLMENT_NOT_ACTIVE));
    assertThat(enrollmentApi.get(id).status()).isEqualTo(EnrollmentStatus.CANCELLED);
  }

  /**
   * Review U7 F2: giáo viên phụ trách đã ngừng → không kích hoạt được (409 {@code
   * ENROLLMENT_TEACHER_REQUIRED}, rollback khoản thu); ghi danh tự đăng ký mới không nhận giáo viên
   * đã ngừng.
   */
  @Test
  void inactiveTeacherBlocksActivationAndIsNotTakenAsCurrentTeacher() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser prospect = createProspect();
    UUID id = selfEnrolled(prospect);
    call(
            put("/api/v1/students/" + prospect.id() + "/teacher"),
            admin,
            "{\"teacherId\":\"" + teacher.id() + "\"}")
        .andExpect(status().isOk());
    jdbc.update("update user_account set status = 'INACTIVE' where id = ?", teacher.id());

    call(post("/api/v1/enrollments/" + id + "/payments"), admin, payment(1_000_000))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ENROLLMENT_TEACHER_REQUIRED"));
    assertThat(count("select count(*) from payment where enrollment_id = ?", id)).isZero();
    assertThat(enrollmentApi.get(id).status()).isEqualTo(EnrollmentStatus.PENDING_PAYMENT);

    // ghi danh tự đăng ký mới: giáo viên hiện tại đã ngừng → để trống cho giáo vụ phân công
    call(post("/api/v1/me/enrollments/" + id + "/cancel"), prospect).andExpect(status().isOk());
    selfEnroll(prospect, openPackage())
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.teacherId").doesNotExist());
  }

  @Test
  void selfEnrollmentWithMultiMonthDiscountTierScalesSessionsAndPrice() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser prospect = createProspect();
    String courseId =
        read(
            call(
                    post("/api/v1/courses"),
                    admin,
                    "{\"name\":\"Khóa ưu đãi "
                        + UUID.randomUUID().toString().substring(0, 6)
                        + "\"}")
                .andExpect(status().isCreated()),
            "$.id");
    String pkgId =
        read(
            call(
                    post("/api/v1/packages"),
                    admin,
                    "{\"courseId\":\""
                        + courseId
                        + "\",\"name\":\"Gói 10 buổi\",\"sessionCount\":10,\"sessionMinutes\":60,"
                        + "\"validityDays\":30,\"priceVnd\":1000000,\"openForSelfEnrollment\":true,"
                        + "\"discountTiers\":[{\"months\":3,\"discountPercent\":10}]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.discountTiers[0].months").value(3))
                .andExpect(jsonPath("$.discountTiers[0].discountPercent").value(10)),
            "$.id");

    String offeringsBody =
        call(get("/api/v1/offerings"), prospect)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(
            JsonPath.<List<Integer>>read(
                offeringsBody,
                "$[?(@.packageId == '" + pkgId + "')].discountTiers[0].finalPriceVnd"))
        .containsExactly(2_700_000);

    // chọn số tháng chưa cấu hình → 400
    call(post("/api/v1/me/enrollments"), prospect, "{\"packageId\":\"" + pkgId + "\",\"months\":4}")
        .andExpect(status().isBadRequest());

    // chọn 3 tháng → nhân buổi, hạn dùng và giảm 10%
    call(post("/api/v1/me/enrollments"), prospect, "{\"packageId\":\"" + pkgId + "\",\"months\":3}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.durationMonths").value(3))
        .andExpect(jsonPath("$.sessionsTotal").value(30))
        .andExpect(jsonPath("$.priceVnd").value(2_700_000));
  }
}
