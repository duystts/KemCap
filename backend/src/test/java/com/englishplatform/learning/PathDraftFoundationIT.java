package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.enrollment.EnrollmentService;
import com.englishplatform.identity.Role;
import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.LearningPathRepository;
import com.englishplatform.learning.internal.path.PathSpec;
import com.englishplatform.learning.internal.test.authoring.Knowledge;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader.PlacementDiagnosis;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import com.englishplatform.support.PlacementDrafts;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * T014 (003 U1): nền bản nháp lộ trình — migration, quyền xem bản nháp (404 cho người không được
 * phép, kể cả học viên chính chủ), lịch sử của bản nháp → 404, bộ đọc chẩn đoán đã lưu và bản chụp
 * không có đáp án.
 */
class PathDraftFoundationIT extends AttemptTestSupport {

  @Autowired CourseService courseService;
  @Autowired EnrollmentService enrollmentService;
  @Autowired LearningPathRepository paths;
  @Autowired PlacementDiagnosisReader reader;
  @Autowired PlatformTransactionManager txManager;

  TestUser admin;
  TestUser teacher;
  TestUser otherTeacher;
  TestUser student;

  @BeforeEach
  void setUp() throws Exception {
    admin = user(Role.ADMIN);
    teacher = user(Role.TEACHER);
    otherTeacher = user(Role.TEACHER);
    student = user(Role.STUDENT);
    UUID courseId =
        courseService
            .createCourse("Khóa " + UUID.randomUUID().toString().substring(0, 8), null)
            .getId();
    CoursePackage pkg =
        courseService.createPackage(courseId, new CourseService.PackageSpec("Gói", 12, 45, 90, 0));
    enrollmentService.create(student.id(), pkg.getId(), teacher.id(), null, admin.id());
  }

  @Test
  void migrationAddsDraftColumnsAndOneDraftIndex() {
    List<String> columns =
        supportJdbc.queryForList(
            "select column_name from information_schema.columns where table_name = 'learning_path'",
            String.class);
    assertThat(columns)
        .contains(
            "source",
            "source_attempt_id",
            "source_submitted_at",
            "diagnosis_snapshot",
            "approved_by",
            "approved_at",
            "archived_at");
    assertThat(
            supportJdbc.queryForObject(
                "select is_nullable from information_schema.columns"
                    + " where table_name = 'learning_path' and column_name = 'created_by'",
                String.class))
        .isEqualTo("YES");
    assertThat(
            supportJdbc.queryForObject(
                "select data_type from information_schema.columns"
                    + " where table_name = 'learning_path' and column_name = 'diagnosis_snapshot'",
                String.class))
        .isEqualTo("jsonb");
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from pg_indexes where indexname = 'learning_path_one_draft_uq'",
                Long.class))
        .isEqualTo(1L);
  }

  @Test
  void onlyAdminAndAssignedTeacherSeeDraftState() throws Exception {
    String url = "/api/v1/students/" + student.id() + "/path-draft";
    for (TestUser staff : List.of(admin, teacher)) {
      call(get(url), staff)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.draft").doesNotExist())
          .andExpect(jsonPath("$.latestPlacement").doesNotExist())
          .andExpect(jsonPath("$.hasActivePath").value(false));
    }
    // học viên chính chủ cũng không biết có bản nháp (FR-P10, OQ-8)
    call(get(url), student)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    call(get(url), otherTeacher).andExpect(status().isNotFound());
    call(get(url), createProspect()).andExpect(status().isNotFound());
    // không phải học viên
    call(get("/api/v1/students/" + teacher.id() + "/path-draft"), admin)
        .andExpect(status().isNotFound());
  }

  @Test
  void draftIsStoredWithSnapshotHiddenFromRevisionsAndActivePath() throws Exception {
    DiagnosisSnapshot snapshot = sampleSnapshot();
    LearningPath draft =
        paths.saveAndFlush(LearningPath.draftFromPlacement(student.id(), null, spec(), snapshot));

    // JSONB đọc lại đúng bản chụp (tất định qua vòng ghi/đọc, NFR-TEST-02)
    LearningPath reloaded =
        new TransactionTemplate(txManager)
            .execute(s -> paths.findById(draft.getId()).orElseThrow());
    assertThat(reloaded.getStatus()).isEqualTo(LearningPath.Status.DRAFT);
    assertThat(reloaded.getSource()).isEqualTo(LearningPath.Source.PLACEMENT);
    assertThat(reloaded.getCreatedBy()).isNull();
    assertThat(reloaded.getSourceAttemptId()).isEqualTo(snapshot.attemptId());
    assertThat(reloaded.getDiagnosisSnapshot()).isEqualTo(snapshot);

    String url = "/api/v1/students/" + student.id() + "/path-draft";
    call(get(url), teacher)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.draft.id").value(draft.getId().toString()))
        .andExpect(jsonPath("$.draft.version").value(0))
        .andExpect(jsonPath("$.draft.generatedBy").doesNotExist())
        .andExpect(jsonPath("$.draft.generatedAt").exists())
        .andExpect(jsonPath("$.draft.sourceAttemptId").value(snapshot.attemptId().toString()))
        .andExpect(jsonPath("$.draft.diagnosis.overallCefr").value("A2"))
        .andExpect(jsonPath("$.draft.diagnosis.notAssessed[0]").value("SPEAKING"))
        .andExpect(jsonPath("$.draft.diagnosis.weakTopics[0].name").value("Hiện tại hoàn thành"))
        .andExpect(jsonPath("$.draft.diagnosis.unknownWords[0].level").value("B2"))
        .andExpect(jsonPath("$.draft.milestones[0].title").value("Khắc phục chủ đề yếu"))
        .andExpect(jsonPath("$.draft.milestones[0].topics[0].status").value("PLANNED"));
    call(get(url), student).andExpect(status().isNotFound());

    // bản nháp không có lịch sử, không lọt vào lộ trình đang dùng (NFR-REL-05)
    for (TestUser staff : List.of(admin, teacher)) {
      call(get("/api/v1/learning-paths/" + draft.getId() + "/revisions"), staff)
          .andExpect(status().isNotFound());
    }
    call(get("/api/v1/students/" + student.id() + "/learning-path"), student)
        .andExpect(status().isNotFound());
    // sửa bản nháp qua đường của lộ trình đang dùng bị chặn, không lộ sự tồn tại (review-U1 F4)
    for (TestUser staff : List.of(admin, teacher)) {
      call(
              put("/api/v1/learning-paths/" + draft.getId()),
              staff,
              "{\"version\":0,\"title\":\"X\",\"milestones\":[],\"reason\":\"Thử\"}")
          .andExpect(status().isNotFound());
    }
    assertThat(paths.findById(draft.getId()).orElseThrow().getTitle())
        .isEqualTo("Lộ trình A2 → B1");

    // tối đa một bản nháp mỗi học viên (FR-P02)
    assertThatThrownBy(
            () ->
                paths.saveAndFlush(
                    LearningPath.draftFromPlacement(student.id(), admin.id(), spec(), snapshot)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void readerSnapshotsStoredPlacementResultWithoutAnswers() throws Exception {
    placement(false, false, 20);
    TestUser prospect = createProspect();
    assertThat(reader.latestCompletedPlacement(prospect.id())).isEmpty();

    UUID attemptId = start(prospect);
    String json = attempt(prospect, attemptId);
    // trả lời sai mọi câu → chủ đề dùng chung yếu (3/3)
    for (String q : questions(json, "SINGLE_CHOICE")) {
      choose(prospect, attemptId, q, wrongOption(q)).andExpect(status().isNoContent());
    }
    for (String q : questions(json, "MULTI_CHOICE")) {
      choose(prospect, attemptId, q, wrongOption(q)).andExpect(status().isNoContent());
    }
    String grammar = questions(json, "SINGLE_CHOICE").getFirst();
    String reading = questions(json, "SINGLE_CHOICE").getLast();
    markUnknown(prospect, attemptId, grammar, "teacher");
    markUnknown(prospect, attemptId, reading, "family", "hanoi");
    // lượt chưa nộp chưa có chẩn đoán
    assertThat(reader.snapshot(attemptId)).isEmpty();
    submit(prospect, attemptId).andExpect(status().isOk());
    // U2: bộ sinh tự tạo bản nháp sau khi nộp (bất đồng bộ) → chờ xong rồi bỏ để test phần đọc
    org.awaitility.Awaitility.await()
        .atMost(java.time.Duration.ofSeconds(15))
        .untilAsserted(
            () ->
                assertThat(
                        supportJdbc.queryForObject(
                            "select count(*) from event_publication where serialized_event like ?",
                            Long.class,
                            "%" + prospect.id() + "%"))
                    .isZero());
    supportJdbc.update("delete from learning_path where student_id = ?", prospect.id());

    // thêm một chủ đề yếu 1/2 (xếp sau 3/3) và một chủ đề đã bị xóa khỏi danh mục (bị bỏ)
    UUID second = UUID.randomUUID();
    supportJdbc.update(
        "insert into test_topic (id, name, active, created_at, updated_at)"
            + " values (?, ?, true, now(), now())",
        second,
        "Chủ đề phụ " + second.toString().substring(0, 8));
    supportJdbc.update(
        "insert into test_attempt_topic (attempt_id, topic_id, wrong, total, weak)"
            + " values (?, ?, 1, 2, true), (?, ?, 2, 2, true)",
        attemptId,
        second,
        attemptId,
        UUID.randomUUID());

    PlacementDiagnosis diagnosis = reader.snapshot(attemptId).orElseThrow();
    DiagnosisSnapshot s = diagnosis.snapshot();
    assertThat(diagnosis.studentId()).isEqualTo(prospect.id());
    assertThat(s.attemptId()).isEqualTo(attemptId);
    assertThat(s.submittedAt()).isNotNull();
    assertThat(s.overallCefr()).isEqualTo("BELOW_A1");
    assertThat(s.skills())
        .extracting(DiagnosisSnapshot.SkillScore::skill)
        .containsExactly(Skill.READING, Skill.GRAMMAR_VOCAB);
    assertThat(s.skills()).allSatisfy(k -> assertThat(k.earned()).isEqualByComparingTo("0"));
    assertThat(s.notAssessed()).containsExactly(Skill.LISTENING, Skill.SPEAKING, Skill.WRITING);
    assertThat(s.knowledge())
        .extracting(DiagnosisSnapshot.KnowledgeScore::knowledge)
        .containsExactly(Knowledge.GRAMMAR, Knowledge.VOCAB, Knowledge.COMPREHENSION);
    String sharedName =
        supportJdbc.queryForObject(
            "select name from test_topic where id = ?", String.class, PlacementDrafts.TOPIC);
    assertThat(s.weakTopics())
        .extracting(
            DiagnosisSnapshot.WeakTopic::topicId,
            DiagnosisSnapshot.WeakTopic::name,
            DiagnosisSnapshot.WeakTopic::wrong,
            DiagnosisSnapshot.WeakTopic::total)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(PlacementDrafts.TOPIC, sharedName, 3, 3),
            org.assertj.core.groups.Tuple.tuple(
                second, "Chủ đề phụ " + second.toString().substring(0, 8), 1, 2));
    assertThat(s.vocabLevel())
        .isEqualTo(
            supportJdbc.queryForObject(
                "select vocab_level from test_attempt where id = ?", String.class, attemptId));
    // theo mức rồi chữ cái, mỗi từ một lần
    List<DiagnosisSnapshot.UnknownWord> expectedWords =
        supportJdbc
            .query(
                "select distinct word, cefr from attempt_unknown_word where attempt_id = ?",
                (rs, i) ->
                    new DiagnosisSnapshot.UnknownWord(
                        rs.getString(1), VocabLevel.valueOf(rs.getString(2))),
                attemptId)
            .stream()
            .sorted(
                java.util.Comparator.comparing(DiagnosisSnapshot.UnknownWord::level)
                    .thenComparing(DiagnosisSnapshot.UnknownWord::word))
            .toList();
    assertThat(expectedWords)
        .extracting(DiagnosisSnapshot.UnknownWord::word)
        .containsExactlyInAnyOrder("teacher", "family", "hanoi");
    assertThat(s.unknownWords()).isEqualTo(expectedWords);

    // nguồn "Sinh lại": lượt COMPLETED gần nhất
    assertThat(reader.latestCompletedPlacement(prospect.id()))
        .map(PlacementDiagnosisReader.LatestPlacement::attemptId)
        .isEqualTo(Optional.of(attemptId));
    call(get("/api/v1/students/" + prospect.id() + "/path-draft"), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.latestPlacement.attemptId").value(attemptId.toString()))
        .andExpect(jsonPath("$.draft").doesNotExist());

    // bản chụp lưu vào bản nháp và trả qua API không có đề, đáp án, câu trả lời (NFR-SEC-03)
    paths.saveAndFlush(LearningPath.draftFromPlacement(prospect.id(), null, spec(), s));
    String body =
        body(
            call(get("/api/v1/students/" + prospect.id() + "/path-draft"), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.draft.diagnosis.attemptId").value(attemptId.toString())));
    String stored =
        supportJdbc.queryForObject(
            "select diagnosis_snapshot::text from learning_path where student_id = ?",
            String.class,
            prospect.id());
    for (String text : List.of(body, stored)) {
      assertThat(text)
          .doesNotContain(
              "\"correct",
              "\"explanation\"",
              "\"rubric\"",
              "\"answers\"",
              "\"paper\"",
              "\"prompt\"",
              "\"selectedOptionIds\"",
              "\"textAnswer\"",
              "She ___ a teacher");
    }
  }

  @Test
  void readerIgnoresUnknownAttempt() {
    assertThat(reader.snapshot(UUID.randomUUID())).isEmpty();
  }

  private void markUnknown(TestUser as, UUID attemptId, String questionId, String... words)
      throws Exception {
    StringBuilder list = new StringBuilder();
    for (String w : words) {
      list.append(list.isEmpty() ? "" : ",").append('"').append(w).append('"');
    }
    call(
            put("/api/v1/attempts/" + attemptId + "/questions/" + questionId + "/unknown-words"),
            as,
            "{\"words\":[" + list + "]}")
        .andExpect(status().isOk());
  }

  private static DiagnosisSnapshot sampleSnapshot() {
    return new DiagnosisSnapshot(
        UUID.randomUUID(),
        Instant.parse("2026-11-30T03:00:00Z"),
        "A2",
        List.of(
            new DiagnosisSnapshot.SkillScore(
                Skill.READING, "A2", new BigDecimal("7.00"), new BigDecimal("10.00"))),
        List.of(Skill.SPEAKING),
        List.of(
            new DiagnosisSnapshot.KnowledgeScore(
                Knowledge.GRAMMAR, new BigDecimal("3.00"), new BigDecimal("8.00"))),
        List.of(new DiagnosisSnapshot.WeakTopic(UUID.randomUUID(), "Hiện tại hoàn thành", 3, 4)),
        "A2",
        List.of(new DiagnosisSnapshot.UnknownWord("reluctant", VocabLevel.B2)));
  }

  private static PathSpec spec() {
    return new PathSpec(
        "Lộ trình A2 → B1",
        List.of(
            new PathSpec.MilestoneSpec(
                null,
                "Khắc phục chủ đề yếu",
                null,
                null,
                List.of(
                    new PathSpec.TopicSpec(
                        null,
                        "Hiện tại hoàn thành",
                        "Sai 3/4 câu ở test đầu vào; ôn và luyện đến khi làm đúng ổn định")))));
  }
}
