package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.learning.LearningEvents.LearningPathApproved;
import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.LearningPathRepository;
import com.englishplatform.learning.internal.path.Milestone;
import com.englishplatform.learning.internal.path.PathSpec;
import com.englishplatform.learning.internal.test.authoring.Skill;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * T027 (003 U3): sửa và duyệt bản nháp — sửa không ghi lịch sử, chống sửa chồng bằng version (409),
 * bản nháp đã bị thay → 404; duyệt khi chưa/đã có lộ trình đang dùng (lý do bắt buộc, lộ trình cũ
 * lưu trữ), bản nháp rỗng → 422, hai lần duyệt chen nhau → một 200 một 409; học viên được báo và
 * xem được lộ trình cũ. Thêm (review-U1 F9, NFR-SEC-02): đổi giáo viên → giáo viên cũ 404 ngay,
 * giáo viên mới sửa/duyệt được.
 */
@RecordApplicationEvents
class PathDraftApprovalIT extends AssignmentTestSupport {

  /** 29/11 18:30 UTC = 30/11 01:30 giờ Việt Nam → lý do mặc định ghi ngày 30/11/2026 (P-4). */
  private static final Instant SUBMITTED = Instant.parse("2026-11-29T18:30:00Z");

  @Autowired LearningPathRepository paths;
  @Autowired ApplicationEvents events;

  // ---- (a) sửa bản nháp

  @Test
  void updateDraftNeedsNoReasonWritesNoRevisionAndRejectsStaleVersion() throws Exception {
    Pair p = pair();
    LearningPath draft = draft(p.student().id(), sampleSpec());
    String url = "/api/v1/path-drafts/" + draft.getId();

    call(put(url), p.teacher(), updateBody("Lộ trình đã sửa", 0))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(draft.getId().toString()))
        .andExpect(jsonPath("$.title").value("Lộ trình đã sửa"))
        .andExpect(jsonPath("$.version").value(1))
        .andExpect(jsonPath("$.diagnosis.overallCefr").value("A2"))
        .andExpect(jsonPath("$.milestones[0].title").value("Chặng mới"))
        .andExpect(jsonPath("$.milestones[0].topics[0].objective").value("Mục tiêu mới"));
    assertThat(revisionCount(draft.getId())).isZero();
    assertThat(statusOf(draft.getId())).isEqualTo("DRAFT");

    // chỉ đổi chặng/mục (tên lộ trình giữ nguyên) → version vẫn tăng đúng 1, trả về ngay
    call(
            put(url),
            p.teacher(),
            updateBody("Lộ trình đã sửa", 1).replace("Mục tiêu mới", "Mục tiêu khác"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(2))
        .andExpect(jsonPath("$.milestones[0].topics[0].objective").value("Mục tiêu khác"));
    assertThat(paths.findById(draft.getId()).orElseThrow().getVersion()).isEqualTo(2L);

    // phiên bản cũ → 409, dữ liệu không đổi (NFR-REL-04)
    call(put(url), p.admin(), updateBody("Ghi đè", 0))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    assertThat(paths.findById(draft.getId()).orElseThrow().getTitle()).isEqualTo("Lộ trình đã sửa");

    // nội dung không hợp lệ → 400
    call(put(url), p.teacher(), "{\"version\":2,\"spec\":{\"title\":\"\",\"milestones\":[]}}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

    // bản nháp bị thay bởi kết quả mới (M-4) → id cũ 404
    supportJdbc.update("delete from learning_path where id = ?", draft.getId());
    draft(p.student().id(), sampleSpec());
    call(put(url), p.teacher(), updateBody("Muộn", 1)).andExpect(status().isNotFound());
    call(post(url + "/approve"), p.teacher(), "{\"version\":1}").andExpect(status().isNotFound());
  }

  // ---- (b) + (f) duyệt khi chưa có lộ trình đang dùng

  @Test
  void approveWithoutActivePathUsesDefaultReasonAndNotifiesStudent() throws Exception {
    Pair p = pair();
    LearningPath draft = draft(p.student().id(), sampleSpec());
    events.clear();

    call(post("/api/v1/path-drafts/" + draft.getId() + "/approve"), p.teacher(), "{\"version\":0}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(draft.getId().toString()))
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.source").value("PLACEMENT"))
        .andExpect(jsonPath("$.sourceSubmittedAt").exists())
        .andExpect(jsonPath("$.approvedBy").value(p.teacher().id().toString()))
        .andExpect(jsonPath("$.approvedAt").exists())
        .andExpect(jsonPath("$.archivedAt").doesNotExist());

    Map<String, Object> row =
        supportJdbc.queryForMap(
            "select status, approved_by, approved_at from learning_path where id = ?",
            draft.getId());
    assertThat(row.get("status")).isEqualTo("ACTIVE");
    assertThat(row.get("approved_by")).isEqualTo(p.teacher().id());
    assertThat(row.get("approved_at")).isNotNull();
    assertThat(revisions(draft.getId()))
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.get("reason"))
                  .isEqualTo("Duyệt lộ trình lập từ test đầu vào ngày 30/11/2026");
              assertThat(r.get("summary")).isEqualTo("Duyệt bản nháp từ test đầu vào");
              assertThat(r.get("changed_by")).isEqualTo(p.teacher().id());
            });
    assertThat(events.stream(LearningPathApproved.class))
        .containsExactly(new LearningPathApproved(draft.getId(), p.student().id()));

    // học viên thấy lộ trình (có nguồn) và nhận thông báo (FR-P14)
    call(get("/api/v1/students/" + p.student().id() + "/learning-path"), p.student())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(draft.getId().toString()))
        .andExpect(jsonPath("$.source").value("PLACEMENT"));
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(
                        supportJdbc.queryForList(
                            "select link from notification where user_id = ?"
                                + " and type = 'LEARNING_PATH_APPROVED'",
                            String.class,
                            p.student().id()))
                    .containsExactly("/student/learning-path"));
    // không còn bản nháp
    call(get("/api/v1/students/" + p.student().id() + "/path-draft"), p.teacher())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.draft").doesNotExist())
        .andExpect(jsonPath("$.hasActivePath").value(true));
  }

  // ---- (c) + (f) duyệt khi đã có lộ trình đang dùng

  @Test
  void approveOverActivePathRequiresReasonAndArchivesOldPath() throws Exception {
    Pair p = pair();
    UUID oldId =
        UUID.fromString(
            read(
                call(
                        post("/api/v1/students/" + p.student().id() + "/learning-path"),
                        p.teacher(),
                        "{\"title\":\"Lộ trình cũ\",\"milestones\":[{\"title\":\"Chặng\","
                            + "\"topics\":[{\"title\":\"A\"}]}]}")
                    .andExpect(status().isCreated()),
                "$.id"));
    LearningPath draft = draft(p.student().id(), sampleSpec());
    String approve = "/api/v1/path-drafts/" + draft.getId() + "/approve";

    for (String body : List.of("{\"version\":0}", "{\"version\":0,\"reason\":\"   \"}")) {
      call(post(approve), p.teacher(), body)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
          .andExpect(jsonPath("$.errors[0].field").value("reason"));
    }
    assertThat(statusOf(oldId)).isEqualTo("ACTIVE");
    assertThat(statusOf(draft.getId())).isEqualTo("DRAFT");

    call(post(approve), p.admin(), "{\"version\":0,\"reason\":\"  Kết quả test mới  \"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.approvedBy").value(p.admin().id().toString()));
    assertThat(statusOf(oldId)).isEqualTo("ARCHIVED");
    assertThat(
            supportJdbc.queryForObject(
                "select archived_at from learning_path where id = ?", Instant.class, oldId))
        .isNotNull();
    assertThat(statusOf(draft.getId())).isEqualTo("ACTIVE");
    assertThat(revisions(draft.getId()))
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.get("reason")).isEqualTo("Kết quả test mới");
              assertThat(r.get("summary"))
                  .isEqualTo("Duyệt bản nháp từ test đầu vào; lưu trữ lộ trình \"Lộ trình cũ\"");
            });
    assertThat(events.stream(LearningPathApproved.class)).hasSize(1);

    // học viên chính chủ xem lộ trình đã lưu trữ (R-09); người ngoài 404
    String archived = "/api/v1/students/" + p.student().id() + "/learning-paths/archived";
    for (TestUser viewer : List.of(p.student(), p.teacher(), p.admin())) {
      call(get(archived), viewer)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.length()").value(1))
          .andExpect(jsonPath("$[0].id").value(oldId.toString()))
          .andExpect(jsonPath("$[0].status").value("ARCHIVED"))
          .andExpect(jsonPath("$[0].source").value("TEACHER"))
          .andExpect(jsonPath("$[0].archivedAt").exists());
    }
    call(get(archived), user(Role.TEACHER)).andExpect(status().isNotFound());
    call(get(archived), user(Role.STUDENT)).andExpect(status().isNotFound());
    call(get("/api/v1/students/" + p.student().id() + "/learning-path"), p.student())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(draft.getId().toString()));
  }

  // ---- (d) bản nháp rỗng

  @Test
  void emptyDraftCannotBeApproved() throws Exception {
    Pair p = pair();
    LearningPath draft = draft(p.student().id(), new PathSpec("Lộ trình rỗng", List.of()));

    call(post("/api/v1/path-drafts/" + draft.getId() + "/approve"), p.teacher(), "{\"version\":0}")
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("PATH_DRAFT_EMPTY"));
    assertThat(statusOf(draft.getId())).isEqualTo("DRAFT");
    assertThat(revisionCount(draft.getId())).isZero();
  }

  // ---- (e) hai lần duyệt chen nhau

  @Test
  void concurrentApprovalsOneSucceedsOtherConflicts() throws Exception {
    Pair p = pair();
    LearningPath draft = draft(p.student().id(), sampleSpec());
    String approve = "/api/v1/path-drafts/" + draft.getId() + "/approve";

    List<String[]> results = parallel(2, () -> call(post(approve), p.teacher(), "{\"version\":0}"));

    assertThat(results.stream().map(r -> r[0]).sorted().toList()).containsExactly("200", "409");
    assertThat(results)
        .filteredOn(r -> r[0].equals("409"))
        .singleElement()
        .satisfies(r -> assertThat(r[1]).contains("CONCURRENT_MODIFICATION"));
    assertThat(statusOf(draft.getId())).isEqualTo("ACTIVE");
    assertThat(revisionCount(draft.getId())).isEqualTo(1L);
  }

  // ---- review-U1 F9: đổi giáo viên có hiệu lực ngay request kế tiếp (NFR-SEC-02)

  @Test
  void teacherChangeMovesDraftAccessImmediately() throws Exception {
    Pair p = pair();
    LearningPath draft = draft(p.student().id(), sampleSpec());
    TestUser newTeacher = user(Role.TEACHER);
    String state = "/api/v1/students/" + p.student().id() + "/path-draft";
    call(get(state), p.teacher()).andExpect(status().isOk());
    call(get(state), newTeacher).andExpect(status().isNotFound());

    enrollmentService.changeTeacherForStudent(
        p.student().id(), newTeacher.id(), "Giáo viên cũ nghỉ", p.admin().id());

    String url = "/api/v1/path-drafts/" + draft.getId();
    call(get(state), p.teacher()).andExpect(status().isNotFound());
    call(put(url), p.teacher(), updateBody("GV cũ", 0)).andExpect(status().isNotFound());
    call(post(url + "/approve"), p.teacher(), "{\"version\":0}").andExpect(status().isNotFound());

    call(get(state), newTeacher)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.draft.id").value(draft.getId().toString()));
    call(put(url), newTeacher, updateBody("GV mới sửa", 0)).andExpect(status().isOk());
    call(post(url + "/approve"), newTeacher, "{\"version\":1}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.approvedBy").value(newTeacher.id().toString()));
  }

  // ---- verify --all R3 (NFR-PRIV-01, FR-P18): ẩn danh hóa xóa cả ARCHIVED lẫn DRAFT, chặn ghi

  @Test
  void anonymizationRemovesArchivedAndDraftAndBlocksWrites() throws Exception {
    Pair p = pair();
    // ACTIVE → ARCHIVED (duyệt bản nháp thứ nhất đè lộ trình giáo viên lập), rồi thêm một DRAFT mới
    call(
            post("/api/v1/students/" + p.student().id() + "/learning-path"),
            p.teacher(),
            "{\"title\":\"Lộ trình cũ\",\"milestones\":[{\"title\":\"Chặng\","
                + "\"topics\":[{\"title\":\"A\"}]}]}")
        .andExpect(status().isCreated());
    LearningPath first = draft(p.student().id(), sampleSpec());
    call(
            post("/api/v1/path-drafts/" + first.getId() + "/approve"),
            p.teacher(),
            "{\"version\":0,\"reason\":\"Kết quả test mới\"}")
        .andExpect(status().isOk());
    LearningPath second = draft(p.student().id(), sampleSpec());
    assertThat(statusCounts(p.student().id()))
        .containsEntry("ARCHIVED", 1L)
        .containsEntry("ACTIVE", 1L)
        .containsEntry("DRAFT", 1L);

    anonymize(p.admin(), p.student().id());

    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(() -> assertThat(statusCounts(p.student().id())).isEmpty());

    // bản nháp cũ đã bị xóa → 404 (không lộ đã từng tồn tại)
    String old = "/api/v1/path-drafts/" + second.getId();
    call(put(old), p.admin(), updateBody("Sau ẩn danh", 0)).andExpect(status().isNotFound());
    call(post(old + "/approve"), p.admin(), "{\"version\":0}").andExpect(status().isNotFound());
    call(delete(old + "?version=0"), p.admin()).andExpect(status().isNotFound());

    // sinh lại cho học viên đã ẩn danh → 409 ANONYMIZED, không tạo dòng nào
    call(
            post("/api/v1/students/" + p.student().id() + "/path-draft"),
            p.admin(),
            "{\"replace\":true}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ANONYMIZED"));
    assertThat(statusCounts(p.student().id())).isEmpty();

    // bản nháp lọt vào sau ẩn danh (chèn thẳng) → sửa/duyệt/bỏ đều 409 ANONYMIZED
    LearningPath stray = draft(p.student().id(), sampleSpec());
    String url = "/api/v1/path-drafts/" + stray.getId();
    call(put(url), p.admin(), updateBody("Sau ẩn danh", 0))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ANONYMIZED"));
    call(post(url + "/approve"), p.admin(), "{\"version\":0}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ANONYMIZED"));
    call(delete(url + "?version=0"), p.admin())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ANONYMIZED"));
    assertThat(statusOf(stray.getId())).isEqualTo("DRAFT");
  }

  // ---- verify --all R5 (review-U2 F1): ẩn danh hóa chờ lần sinh nháp đang giữ khóa commit

  @Test
  void anonymizationWaitsForInFlightDraftAndRemovesIt() throws Exception {
    Pair p = pair();
    String key = LearningPathRepository.lockKey(p.student().id());
    CountDownLatch locked = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    ExecutorService pool = Executors.newSingleThreadExecutor();
    try {
      // lần sinh nháp "đang chạy": giữ khóa học viên, đã chèn bản nháp nhưng chưa commit
      Future<UUID> inFlight =
          pool.submit(
              () ->
                  new TransactionTemplate(txManager)
                      .execute(
                          tx -> {
                            paths.lockStudentPaths(key);
                            UUID id = draft(p.student().id(), sampleSpec()).getId();
                            locked.countDown();
                            try {
                              release.await(20, TimeUnit.SECONDS);
                            } catch (InterruptedException e) {
                              Thread.currentThread().interrupt();
                            }
                            return id;
                          }));
      assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

      anonymize(p.admin(), p.student().id());

      // listener ẩn danh phải đứng chờ khóa tư vấn (advisory) thay vì xóa trước khi bản nháp commit
      await()
          .atMost(Duration.ofSeconds(15))
          .untilAsserted(
              () ->
                  assertThat(
                          supportJdbc.queryForObject(
                              "select count(*) from pg_locks where locktype = 'advisory'"
                                  + " and not granted",
                              Long.class))
                      .isPositive());
      release.countDown();
      UUID draftId = inFlight.get(20, TimeUnit.SECONDS);
      assertThat(draftId).isNotNull();

      await()
          .atMost(Duration.ofSeconds(15))
          .untilAsserted(() -> assertThat(statusCounts(p.student().id())).isEmpty());
    } finally {
      release.countDown();
      pool.shutdownNow();
    }
  }

  // ---- hỗ trợ

  private void anonymize(TestUser admin, UUID studentId) throws Exception {
    UUID request =
        UUID.fromString(
            read(
                call(
                        post("/api/v1/data-subject-requests"),
                        admin,
                        "{\"studentId\":\""
                            + studentId
                            + "\",\"requesterName\":\"Người yêu cầu\",\"type\":\"ERASURE\","
                            + "\"receivedOn\":\""
                            + LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                            + "\"}")
                    .andExpect(status().isCreated()),
                "$.id"));
    call(
            post("/api/v1/data-subject-requests/" + request + "/anonymize"),
            admin,
            "{\"confirm\":true}")
        .andExpect(status().isOk());
  }

  private Map<String, Long> statusCounts(UUID studentId) {
    Map<String, Long> counts = new java.util.TreeMap<>();
    supportJdbc
        .queryForList(
            "select status, count(*) as n from learning_path where student_id = ? group by status",
            studentId)
        .forEach(r -> counts.put((String) r.get("status"), ((Number) r.get("n")).longValue()));
    return counts;
  }

  private LearningPath draft(UUID studentId, PathSpec spec) {
    DiagnosisSnapshot snapshot =
        new DiagnosisSnapshot(
            UUID.randomUUID(),
            SUBMITTED,
            "A2",
            List.of(
                new DiagnosisSnapshot.SkillScore(
                    Skill.READING, "A2", new BigDecimal("7.00"), new BigDecimal("10.00"))),
            List.of(Skill.SPEAKING),
            List.of(),
            List.of(),
            null,
            List.of());
    return paths.saveAndFlush(LearningPath.draftFromPlacement(studentId, null, spec, snapshot));
  }

  private static PathSpec sampleSpec() {
    return new PathSpec(
        "Lộ trình A2 → B1",
        List.of(
            new PathSpec.MilestoneSpec(
                null,
                "Nâng kỹ năng lên B1",
                null,
                Milestone.Status.PLANNED,
                List.of(new PathSpec.TopicSpec(null, "Đọc: A2 → B1", null)))));
  }

  private static String updateBody(String title, long version) {
    return "{\"version\":"
        + version
        + ",\"spec\":{\"title\":\""
        + title
        + "\",\"milestones\":[{\"title\":\"Chặng mới\",\"targetDate\":\"2027-01-15\","
        + "\"topics\":[{\"title\":\"Chủ đề\",\"objective\":\"Mục tiêu mới\"}]}]}}";
  }

  private String statusOf(UUID pathId) {
    return supportJdbc.queryForObject(
        "select status from learning_path where id = ?", String.class, pathId);
  }

  private long revisionCount(UUID pathId) {
    return supportJdbc.queryForObject(
        "select count(*) from path_revision where path_id = ?", Long.class, pathId);
  }

  private List<Map<String, Object>> revisions(UUID pathId) {
    return supportJdbc.queryForList(
        "select reason, summary, changed_by from path_revision where path_id = ?", pathId);
  }
}
