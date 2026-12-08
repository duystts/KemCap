package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.learning.LearningEvents.PathDraftReady;
import com.englishplatform.learning.LearningEvents.TestAttemptCompleted;
import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.LearningPathRepository;
import com.englishplatform.learning.internal.path.Milestone;
import com.englishplatform.learning.internal.path.PathSpec;
import com.englishplatform.learning.internal.path.draft.PathDraftGenerator;
import com.englishplatform.learning.internal.path.draft.PathDraftProperties;
import com.englishplatform.learning.internal.path.draft.PathDraftService;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * T025 (003 U2): tự sinh bản nháp khi lượt test đầu vào chấm xong — nộp bài toàn trắc nghiệm, chấm
 * xong câu tự luận cuối; phát lại event không sinh thêm (NFR-REL-01); lượt mới thay, lượt cũ hoàn
 * tất muộn không đè (OQ-9); bài được giao và chấm lại không sinh (M-1); học viên không thấy; ẩn
 * danh hóa xóa bản nháp (NFR-PRIV-01).
 *
 * <p>Listener chạy bất đồng bộ sau commit nên event của nó không được {@link ApplicationEvents} ghi
 * (chỉ ghi luồng test): kiểm {@code PathDraftReady} qua thông báo do module notification tạo, và
 * qua {@link ApplicationEvents} khi gọi thẳng service.
 */
@RecordApplicationEvents
class PathDraftGenerationIT extends AssignmentTestSupport {

  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

  @Autowired LearningPathRepository paths;
  @Autowired PathDraftService service;
  @Autowired PlacementDiagnosisReader reader;
  @Autowired ApplicationEventPublisher publisher;
  @Autowired ApplicationEvents events;

  // ---- (a) + (g): nộp lượt toàn trắc nghiệm → có bản nháp đúng luật; học viên không thấy

  @Test
  void choiceOnlyPlacementCreatesDraftWithinSecondsAndNotifiesStaffOnly() throws Exception {
    Pair p = pair();
    placement(p.admin(), false, false, 20);
    UUID attemptId = submitWrong(p.student());

    LearningPath draft = awaitDraft(p.student().id());
    assertThat(draft.getSource()).isEqualTo(LearningPath.Source.PLACEMENT);
    assertThat(draft.getSourceAttemptId()).isEqualTo(attemptId);
    assertThat(draft.getCreatedBy()).isNull();
    assertThat(draft.getDiagnosisSnapshot())
        .isEqualTo(reader.snapshot(attemptId).orElseThrow().snapshot());
    assertThat(draft.getSourceSubmittedAt()).isEqualTo(draft.getDiagnosisSnapshot().submittedAt());

    // nội dung khớp bộ sinh trên đúng bản chụp đã lưu; sai mọi câu → chủ đề yếu, Dưới A1 → A1
    PathSpec tree = tree(draft.getId());
    assertThat(tree)
        .isEqualTo(
            PathDraftGenerator.generate(
                draft.getDiagnosisSnapshot(), PathDraftProperties.DEFAULTS));
    assertThat(tree.title()).isEqualTo("Lộ trình Dưới A1 → A1");
    assertThat(tree.milestones().getFirst().title()).isEqualTo("Khắc phục chủ đề yếu");
    assertThat(tree.milestones().getLast().title()).isEqualTo("Nâng kỹ năng lên A1");
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from topic t join milestone m on m.id = t.milestone_id"
                    + " where m.path_id = ? and (t.status <> 'PLANNED' or m.status <> 'PLANNED'"
                    + " or m.target_date is not null)",
                Long.class,
                draft.getId()))
        .isZero();

    // PathDraftReady → giáo viên phụ trách và giáo vụ, không học viên
    awaitListenersDone(p.student().id());
    String name = fullName(p.student().id());
    assertThat(draftNotices(p.teacher().id()))
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.get("title")).isEqualTo("Có bản nháp lộ trình cho " + name);
              assertThat(n.get("link"))
                  .isEqualTo("/teacher/students/" + p.student().id() + "?tab=path");
            });
    assertThat(draftNotices(p.admin().id()))
        .singleElement()
        .satisfies(
            n ->
                assertThat(n.get("link"))
                    .isEqualTo("/admin/students/" + p.student().id() + "?tab=path"));
    assertThat(draftNotices(p.student().id())).isEmpty();

    // (g) học viên không thấy bản nháp; lộ trình đang dùng vẫn như cũ (chưa có)
    call(get("/api/v1/students/" + p.student().id() + "/path-draft"), p.student())
        .andExpect(status().isNotFound());
    call(get("/api/v1/students/" + p.student().id() + "/learning-path"), p.student())
        .andExpect(status().isNotFound());
    call(get("/api/v1/students/" + p.student().id() + "/path-draft"), p.teacher())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.draft.id").value(draft.getId().toString()))
        .andExpect(jsonPath("$.draft.sourceAttemptId").value(attemptId.toString()));
  }

  // ---- (b) + (f): có tự luận → chỉ sinh khi chấm xong câu cuối; chấm lại không sinh lại

  @Test
  void essayPlacementGeneratesOnlyAfterLastEssayGradedAndRegradeDoesNotRegenerate()
      throws Exception {
    Pair p = pair();
    placement(p.admin(), true, false, 20);
    UUID attemptId = start(p.student());
    answerAllCorrectly(p.student(), attemptId);
    submit(p.student(), attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("AWAITING_GRADING"));
    awaitListenersDone(p.student().id());
    assertThat(draftOf(p.student().id())).isEmpty();

    String essay = questions(attempt(p.student(), attemptId), "ESSAY").getFirst();
    grade(p.admin(), attemptId, essay, "4")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    LearningPath draft = awaitDraft(p.student().id());
    assertThat(draft.getSourceAttemptId()).isEqualTo(attemptId);

    // (f) giáo viên bỏ bản nháp, sau đó chấm lại làm đổi điểm → TestAttemptResultUpdated không sinh
    awaitListenersDone(p.student().id());
    supportJdbc.update("delete from learning_path where id = ?", draft.getId());
    grade(p.admin(), attemptId, essay, "2").andExpect(status().isOk());
    awaitListenersDone(p.student().id());
    assertThat(draftOf(p.student().id())).isEmpty();
  }

  // ---- (c): phát lại cùng event / đã duyệt từ đúng lượt → không tạo thêm, không phát thêm

  @Test
  void replayingCompletionDoesNotCreateOrNotifyAgain() throws Exception {
    Pair p = pair();
    placement(p.admin(), false, false, 20);
    UUID attemptId = submitWrong(p.student());
    LearningPath draft = awaitDraft(p.student().id());
    awaitListenersDone(p.student().id());

    events.clear();
    assertThat(service.generateFromAttempt(attemptId, null)).isEmpty();
    assertThat(events.stream(PathDraftReady.class)).isEmpty();

    // registry phát lại event sau khởi động lại
    new TransactionTemplate(txManager)
        .executeWithoutResult(
            s ->
                publisher.publishEvent(
                    new TestAttemptCompleted(attemptId, p.student().id(), "PLACEMENT", false)));
    awaitListenersDone(p.student().id());
    LearningPath after = draftOf(p.student().id()).orElseThrow();
    assertThat(after.getId()).isEqualTo(draft.getId());
    assertThat(after.getVersion()).isEqualTo(draft.getVersion());
    assertThat(draftNotices(p.teacher().id())).hasSize(1);

    // đã duyệt từ đúng lượt này (U3 duyệt tại chỗ DRAFT → ACTIVE) → không sinh lại
    supportJdbc.update("update learning_path set status = 'ACTIVE' where id = ?", draft.getId());
    assertThat(service.generateFromAttempt(attemptId, null)).isEmpty();
    assertThat(draftOf(p.student().id())).isEmpty();
    assertThat(events.stream(PathDraftReady.class)).isEmpty();
  }

  // ---- (d): lượt mới thay bản nháp (replaced=true); lượt cũ hoàn tất muộn không đè (OQ-9)

  @Test
  void newerAttemptReplacesDraftButOlderAttemptCompletingLateDoesNot() throws Exception {
    Pair p = pair();
    placement(p.admin(), true, false, 20);
    // lượt A có tự luận, nộp trước nhưng chấm sau
    UUID older = start(p.student());
    answerAllCorrectly(p.student(), older);
    submit(p.student(), older).andExpect(status().isOk());
    String essay = questions(attempt(p.student(), older), "ESSAY").getFirst();

    // lượt B toàn trắc nghiệm, nộp sau → bản nháp từ B
    placement(p.admin(), false, false, 20);
    allowRetake(p);
    UUID newer = submitWrong(p.student());
    LearningPath fromNewer = awaitDraft(p.student().id());
    assertThat(fromNewer.getSourceAttemptId()).isEqualTo(newer);
    awaitListenersDone(p.student().id());

    // chấm xong A (nộp sớm hơn B) → bản nháp giữ nguyên
    grade(p.admin(), older, essay, "4")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    awaitListenersDone(p.student().id());
    LearningPath kept = draftOf(p.student().id()).orElseThrow();
    assertThat(kept.getId()).isEqualTo(fromNewer.getId());
    assertThat(kept.getSourceAttemptId()).isEqualTo(newer);
    assertThat(draftNotices(p.teacher().id())).hasSize(1);

    // lượt C nộp sau B → thay bản nháp (kể cả đã sửa), báo "đã thay bản cũ"
    supportJdbc.update(
        "update learning_path set title = 'Giáo viên đã sửa' where id = ?", fromNewer.getId());
    allowRetake(p);
    UUID latest = submitWrong(p.student());
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () ->
                assertThat(draftOf(p.student().id()))
                    .map(LearningPath::getSourceAttemptId)
                    .contains(latest));
    awaitListenersDone(p.student().id());
    assertThat(paths.findById(fromNewer.getId())).isEmpty();
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from learning_path where student_id = ?",
                Long.class,
                p.student().id()))
        .isEqualTo(1L);
    assertThat(draftNotices(p.teacher().id()))
        .extracting(n -> n.get("title"))
        .contains("Có bản nháp lộ trình cho " + fullName(p.student().id()) + " (đã thay bản cũ)");
  }

  // ---- (d2) OQ-9 với lộ trình đã duyệt (review-U2 F3): lượt cũ hoàn tất muộn không sinh nháp

  @Test
  void olderAttemptCompletingAfterNewerPathApprovedDoesNotCreateDraft() throws Exception {
    Pair p = pair();
    placement(p.admin(), true, false, 20);
    UUID older = start(p.student());
    answerAllCorrectly(p.student(), older);
    submit(p.student(), older).andExpect(status().isOk());
    String essay = questions(attempt(p.student(), older), "ESSAY").getFirst();

    placement(p.admin(), false, false, 20);
    allowRetake(p);
    submitWrong(p.student());
    LearningPath fromNewer = awaitDraft(p.student().id());
    awaitListenersDone(p.student().id());
    call(
            post("/api/v1/path-drafts/" + fromNewer.getId() + "/approve"),
            p.teacher(),
            "{\"version\":" + fromNewer.getVersion() + "}")
        .andExpect(status().isOk());
    awaitListenersDone(p.student().id());

    grade(p.admin(), older, essay, "4")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    awaitListenersDone(p.student().id());
    assertThat(draftOf(p.student().id())).isEmpty();
    assertThat(draftNotices(p.teacher().id())).hasSize(1);
    events.clear();
    assertThat(service.generateFromAttempt(older, null)).isEmpty();
    assertThat(events.stream(PathDraftReady.class)).isEmpty();
  }

  // ---- (a2) học viên chưa có giáo viên (review-U2 F7): có nháp, chỉ giáo vụ được báo

  @Test
  void studentWithoutTeacherGetsDraftAndOnlyAdminsAreNotified() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser prospect = createProspect();
    placement(admin, false, false, 20);
    submitWrong(prospect);

    LearningPath draft = awaitDraft(prospect.id());
    assertThat(draft.getCreatedBy()).isNull();
    awaitListenersDone(prospect.id());
    List<Map<String, Object>> recipients =
        supportJdbc.queryForList(
            "select u.id, u.role from notification n join user_account u on u.id = n.user_id"
                + " where n.type = 'PATH_DRAFT_READY' and n.about_student_id = ?",
            prospect.id());
    assertThat(recipients)
        .isNotEmpty()
        .allSatisfy(r -> assertThat(r.get("role")).isEqualTo("ADMIN"));
    assertThat(recipients).extracting(r -> r.get("id")).contains(admin.id());
    call(get("/api/v1/students/" + prospect.id() + "/path-draft"), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.draft.id").value(draft.getId().toString()));
  }

  // ---- (e): bài được giao (kể cả mục đích Cả hai) → không sinh

  @Test
  void assignedTestDoesNotGenerateDraft() throws Exception {
    Pair p = pair();
    UUID testId = publishedTest(p.teacher(), "BOTH", false);
    UUID assignment = assigned(p.teacher(), testId, p.student().id(), null, false);
    UUID attemptId = started(p.student(), assignment);
    String json = attempt(p.student(), attemptId);
    for (String q : questions(json, "SINGLE_CHOICE")) {
      choose(p.student(), attemptId, q, wrongOption(q));
    }
    submit(p.student(), attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    awaitListenersDone(p.student().id());
    assertThat(draftOf(p.student().id())).isEmpty();
    assertThat(service.generateFromAttempt(attemptId, null)).isEmpty();
    assertThat(draftOf(p.student().id())).isEmpty();
  }

  // ---- (h): ẩn danh hóa → bản nháp bị xóa, không sinh lại

  @Test
  void anonymizationRemovesDraftAndBlocksGeneration() throws Exception {
    Pair p = pair();
    placement(p.admin(), false, false, 20);
    UUID attemptId = submitWrong(p.student());
    awaitDraft(p.student().id());
    awaitListenersDone(p.student().id());

    UUID request =
        UUID.fromString(
            read(
                call(
                        post("/api/v1/data-subject-requests"),
                        p.admin(),
                        "{\"studentId\":\""
                            + p.student().id()
                            + "\",\"requesterName\":\"Người yêu cầu\",\"type\":\"ERASURE\","
                            + "\"receivedOn\":\""
                            + LocalDate.now(VN)
                            + "\"}")
                    .andExpect(status().isCreated()),
                "$.id"));
    call(
            post("/api/v1/data-subject-requests/" + request + "/anonymize"),
            p.admin(),
            "{\"confirm\":true}")
        .andExpect(status().isOk());
    awaitListenersDone(p.student().id());

    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from learning_path where student_id = ?",
                Long.class,
                p.student().id()))
        .isZero();
    events.clear();
    assertThat(service.generateFromAttempt(attemptId, null)).isEmpty();
    assertThat(events.stream(PathDraftReady.class)).isEmpty();
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from learning_path where student_id = ?",
                Long.class,
                p.student().id()))
        .isZero();
  }

  // ---- hỗ trợ

  /** Bắt đầu lượt test đầu vào, trả lời sai mọi câu trắc nghiệm, nộp; trả id lượt. */
  private UUID submitWrong(TestUser student) throws Exception {
    UUID attemptId = start(student);
    String json = attempt(student, attemptId);
    for (String q : questions(json, "SINGLE_CHOICE")) {
      choose(student, attemptId, q, wrongOption(q)).andExpect(status().isNoContent());
    }
    for (String q : questions(json, "MULTI_CHOICE")) {
      choose(student, attemptId, q, wrongOption(q)).andExpect(status().isNoContent());
    }
    submit(student, attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    return attemptId;
  }

  private void allowRetake(Pair p) throws Exception {
    call(post("/api/v1/students/" + p.student().id() + "/placement-retake"), p.admin())
        .andExpect(status().isNoContent());
  }

  private org.springframework.test.web.servlet.ResultActions grade(
      TestUser as, UUID attemptId, String essay, String points) throws Exception {
    return call(
        put("/api/v1/attempts/" + attemptId + "/answers/" + essay + "/grade"),
        as,
        "{\"points\":" + points + ",\"comment\":\"Bố cục tốt\"}");
  }

  /** NFR-PERF-01: bản nháp có trong ≤ 5 s sau khi lượt chấm xong. */
  private LearningPath awaitDraft(UUID studentId) {
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> assertThat(draftOf(studentId)).isPresent());
    return draftOf(studentId).orElseThrow();
  }

  private Optional<LearningPath> draftOf(UUID studentId) {
    return paths.findByStudentIdAndStatus(studentId, LearningPath.Status.DRAFT);
  }

  /** Mọi listener của các event nhắc tới học viên đã chạy xong không lỗi (publication bị xóa). */
  private void awaitListenersDone(UUID studentId) {
    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(
            () ->
                assertThat(
                        supportJdbc.queryForObject(
                            "select count(*) from event_publication where serialized_event like ?",
                            Long.class,
                            "%" + studentId + "%"))
                    .isZero());
  }

  /** Cây chặng → mục của lộ trình dạng {@link PathSpec} (bỏ id) để so với bộ sinh. */
  private PathSpec tree(UUID pathId) {
    return new TransactionTemplate(txManager)
        .execute(
            s -> {
              LearningPath path = paths.findById(pathId).orElseThrow();
              List<PathSpec.MilestoneSpec> milestones =
                  path.getMilestones().stream()
                      .map(
                          (Milestone m) ->
                              new PathSpec.MilestoneSpec(
                                  null,
                                  m.getTitle(),
                                  m.getTargetDate(),
                                  m.getStatus(),
                                  m.getTopics().stream()
                                      .map(
                                          t ->
                                              new PathSpec.TopicSpec(
                                                  null, t.getTitle(), t.getObjective()))
                                      .toList()))
                      .toList();
              return new PathSpec(path.getTitle(), milestones);
            });
  }

  private List<Map<String, Object>> draftNotices(UUID userId) {
    return supportJdbc.queryForList(
        "select title, link from notification where user_id = ? and type = 'PATH_DRAFT_READY'"
            + " order by created_at",
        userId);
  }

  private String fullName(UUID userId) {
    return supportJdbc.queryForObject(
        "select full_name from user_account where id = ?", String.class, userId);
  }
}
