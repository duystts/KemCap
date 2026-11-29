package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.learning.LearningEvents.EssayGradingRequested;
import com.englishplatform.learning.LearningEvents.TestAttemptCompleted;
import com.englishplatform.learning.LearningEvents.TestAttemptResultUpdated;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/** T112: giao chấm, chấm tự luận, hoàn tất lượt (FR-S18, R-16, M-11, NFR-PRIV-04/05). */
@RecordApplicationEvents
class GradingIT extends AssignmentTestSupport {

  record Setup(Placement p, TestUser student, UUID attemptId, String essay) {}

  private Setup submittedWithEssay() throws Exception {
    Placement p = placement(true, false, 30);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    answerAllCorrectly(student, attemptId);
    String essay = questions(attempt(student, attemptId), "ESSAY").getFirst();
    submit(student, attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("AWAITING_GRADING"))
        .andExpect(jsonPath("$.skills[?(@.skill == 'WRITING')].pending").value(true))
        .andExpect(jsonPath("$.skills[?(@.skill == 'WRITING')].cefr").value(nullValue()));
    return new Setup(p, student, attemptId, essay);
  }

  private static org.hamcrest.Matcher<Iterable<?>> nullValue() {
    return org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue());
  }

  @Test
  void assignedTeacherGradesLastEssayAndAttemptCompletes(ApplicationEvents events)
      throws Exception {
    Setup s = submittedWithEssay();
    TestUser grader = user(Role.TEACHER);
    TestUser otherTeacher = user(Role.TEACHER);

    call(
            put("/api/v1/attempts/" + s.attemptId() + "/grader"),
            s.p().admin(),
            "{\"teacherId\":\"" + grader.id() + "\"}")
        .andExpect(status().isNoContent());
    assertThat(events.stream(EssayGradingRequested.class))
        .containsExactly(new EssayGradingRequested(s.attemptId(), grader.id()));

    // hàng đợi của giáo viên được giao chỉ có lượt này
    call(get("/api/v1/grading/attempts?status=AWAITING_GRADING"), grader)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].attemptId").value(s.attemptId().toString()))
        .andExpect(jsonPath("$[0].pendingQuestions").value(1));
    call(get("/api/v1/grading/attempts"), otherTeacher)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    // bài làm cho người chấm: tên, câu tự luận, số từ, cờ âm thanh; không có thông tin liên hệ
    String view = attempt(grader, s.attemptId());
    assertThat(JsonPath.<String>read(view, "$.studentName")).isNotBlank();
    assertThat(JsonPath.<Integer>read(view, "$.essays[0].wordCount")).isEqualTo(5);
    assertThat(JsonPath.<String>read(view, "$.essays[0].rubric")).isEqualTo("Ngữ pháp, từ vựng");
    assertThat(JsonPath.<Boolean>read(view, "$.audioIssueReported")).isFalse();
    for (String key : List.of("email", "phone", "dateOfBirth")) {
      assertThat(JsonPath.<List<Object>>read(view, "$.." + key)).as(key).isEmpty();
    }
    assertThat(view).doesNotContain(s.student().email());
    // người chấm không xem được hồ sơ học viên (NFR-PRIV-04)
    call(get("/api/v1/students/" + s.student().id() + "/profile"), grader)
        .andExpect(status().isNotFound());

    // giáo viên khác: 404 khi xem và khi chấm
    call(get("/api/v1/attempts/" + s.attemptId()), otherTeacher).andExpect(status().isNotFound());
    grade(otherTeacher, s, "3").andExpect(status().isNotFound());

    grade(grader, s, "5.5")
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("POINTS_OUT_OF_RANGE"));
    grade(grader, s, "-1")
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("POINTS_OUT_OF_RANGE"));

    grade(grader, s, "4")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.essays[0].points").value(4.0))
        .andExpect(jsonPath("$.essays[0].comment").value("Bố cục tốt"))
        .andExpect(
            jsonPath("$.result.skills[?(@.skill == 'WRITING')].pending")
                .value(org.hamcrest.Matchers.contains(false)));

    Map<String, Object> answer =
        supportJdbc.queryForMap(
            "select graded_by, graded_at, points from test_answer"
                + " where attempt_id = ? and question_id = ?",
            s.attemptId(),
            UUID.fromString(s.essay()));
    assertThat(answer.get("graded_by")).isEqualTo(grader.id());
    assertThat(answer.get("graded_at")).isNotNull();
    Map<String, Object> attempt =
        supportJdbc.queryForMap(
            "select status, overall_cefr from test_attempt where id = ?", s.attemptId());
    assertThat(attempt.get("status")).isEqualTo("COMPLETED");
    // A1 3/3, A2 3/3, B1 (tự luận) 4/5 = 0,80 → B1
    assertThat(attempt.get("overall_cefr")).isEqualTo("B1");
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from test_attempt_skill where attempt_id = ? and pending",
                Long.class,
                s.attemptId()))
        .isZero();
    assertThat(events.stream(TestAttemptCompleted.class))
        .containsExactly(
            new TestAttemptCompleted(s.attemptId(), s.student().id(), "PLACEMENT", true));

    call(get("/api/v1/attempts/" + s.attemptId()), s.student())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.overallCefr").value("B1"))
        .andExpect(
            jsonPath("$.answers[?(@.questionId == '" + s.essay() + "')].graderComment")
                .value(org.hamcrest.Matchers.contains("Bố cục tốt")));
  }

  @Test
  void adminGradesWithoutAssigningAndTeacherWithoutAssignmentCannot() throws Exception {
    Setup s = submittedWithEssay();
    TestUser teacher = user(Role.TEACHER);
    grade(teacher, s, "2").andExpect(status().isNotFound());
    call(get("/api/v1/grading/attempts?status=AWAITING_GRADING"), s.p().admin())
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$[?(@.attemptId == '" + s.attemptId() + "')].studentName")
                .value(org.hamcrest.Matchers.hasSize(1)));
    grade(s.p().admin(), s, "2.5").andExpect(status().isOk());
    assertThat(
            supportJdbc.queryForObject(
                "select status from test_attempt where id = ?", String.class, s.attemptId()))
        .isEqualTo("COMPLETED");
  }

  /**
   * T249 (Clarification 2026-11-29, FR-S19): giáo vụ và giáo viên được giao chấm thấy điểm từng câu
   * trắc nghiệm ở màn chấm (kể cả phản hồi chấm); chủ lượt vẫn bị ẩn (AnswerLeakIT).
   */
  @Test
  void staffSeesPerQuestionObjectivePointsButOwnerDoesNot() throws Exception {
    Setup s = submittedWithEssay();
    TestUser grader = user(Role.TEACHER);
    call(
            put("/api/v1/attempts/" + s.attemptId() + "/grader"),
            s.p().admin(),
            "{\"teacherId\":\"" + grader.id() + "\"}")
        .andExpect(status().isNoContent());

    for (TestUser staff : List.of(s.p().admin(), grader)) {
      String view = attempt(staff, s.attemptId());
      List<Object> choicePoints =
          JsonPath.read(view, "$.result.answers[?(@.yourAnswer.textAnswer == null)].points");
      assertThat(choicePoints).isNotEmpty().doesNotContainNull();
      // vẫn không có đáp án đúng trong kết quả test đầu vào
      assertThat(JsonPath.<List<Object>>read(view, "$.result..correctOptionIds"))
          .allMatch(v -> v == null);
    }
    String graded =
        grade(grader, s, "4")
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(
            JsonPath.<List<Object>>read(
                graded, "$.result.answers[?(@.yourAnswer.textAnswer == null)].points"))
        .isNotEmpty()
        .doesNotContainNull();

    String own = attempt(s.student(), s.attemptId());
    assertThat(
            JsonPath.<List<Object>>read(
                own, "$.answers[?(@.yourAnswer.textAnswer == null)].points"))
        .isNotEmpty()
        .containsOnlyNulls();
  }

  /**
   * T255 (Clarification 2026-11-29, FR-S18): giáo vụ/người chấm chấm lại lượt đã hoàn tất; điểm đổi
   * thì phát {@code TestAttemptResultUpdated} (một lần mỗi lần chấm lại), điểm không đổi thì không.
   */
  @Test
  void regradingCompletedAttemptNotifiesOnlyWhenPointsChange(ApplicationEvents events)
      throws Exception {
    Setup s = submittedWithEssay();
    grade(s.p().admin(), s, "4").andExpect(status().isOk());
    assertThat(events.stream(TestAttemptCompleted.class)).hasSize(1);
    // lần chấm đầu (hoàn tất) không phải "cập nhật"
    assertThat(events.stream(TestAttemptResultUpdated.class)).isEmpty();

    // cùng điểm (chỉ đổi nhận xét): không báo
    grade(s.p().admin(), s, "4.0").andExpect(status().isOk());
    assertThat(events.stream(TestAttemptResultUpdated.class)).isEmpty();

    grade(s.p().admin(), s, "2").andExpect(status().isOk());
    assertThat(events.stream(TestAttemptResultUpdated.class))
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.attemptId()).isEqualTo(s.attemptId());
              assertThat(e.studentId()).isEqualTo(s.student().id());
              assertThat(e.source()).isEqualTo("PLACEMENT");
              assertThat(e.updatedAt()).isNotNull();
            });
    // không phát lại "hoàn tất"
    assertThat(events.stream(TestAttemptCompleted.class)).hasSize(1);
  }

  @Test
  void graderMustBeActiveTeacher() throws Exception {
    Setup s = submittedWithEssay();
    call(
            put("/api/v1/attempts/" + s.attemptId() + "/grader"),
            s.p().admin(),
            "{\"teacherId\":\"" + s.student().id() + "\"}")
        .andExpect(status().isBadRequest());
  }

  /**
   * T183 (U8, FR-S25, FR-S26): giáo viên giao bài thấy lượt của học viên mình phụ trách trong hàng
   * đợi {@code source=ASSIGNMENT} và chấm được; giáo viên khác 404; chấm câu cuối → COMPLETED, có
   * điểm 0–10.
   */
  @Test
  void assignerGradesAssignmentAttemptAndOtherTeacherCannot(ApplicationEvents events)
      throws Exception {
    Pair p = pair();
    TestUser otherTeacher = user(Role.TEACHER);
    UUID testId = publishedTest(p.teacher(), "TEACHING", true);
    UUID assignmentId = assigned(p.teacher(), testId, p.student().id(), null, false);
    UUID attemptId = started(p.student(), assignmentId);
    answerAllCorrectly(p.student(), attemptId);
    String essay = questions(attempt(p.student(), attemptId), "ESSAY").getFirst();
    submit(p.student(), attemptId).andExpect(status().isOk());

    call(get("/api/v1/grading/attempts?status=AWAITING_GRADING&source=ASSIGNMENT"), p.teacher())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].attemptId").value(attemptId.toString()))
        .andExpect(jsonPath("$[0].source").value("ASSIGNMENT"));
    call(get("/api/v1/grading/attempts?source=PLACEMENT"), p.teacher())
        .andExpect(jsonPath("$.length()").value(0));
    call(get("/api/v1/grading/attempts?source=ASSIGNMENT"), otherTeacher)
        .andExpect(jsonPath("$.length()").value(0));
    call(get("/api/v1/attempts/" + attemptId), otherTeacher).andExpect(status().isNotFound());
    String path = "/api/v1/attempts/" + attemptId + "/answers/" + essay + "/grade";
    call(put(path), otherTeacher, "{\"points\":3}").andExpect(status().isNotFound());

    // giáo viên phụ trách thấy hướng dẫn chấm vì chấm được
    assertThat(JsonPath.<String>read(attempt(p.teacher(), attemptId), "$.essays[0].rubric"))
        .isEqualTo("Ngữ pháp, từ vựng");
    // 4 + 3,5 = 7,5 / 9 = 8,33… → 8,3
    call(put(path), p.teacher(), "{\"points\":3.5,\"comment\":\"Khá\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.result.score10").value(8.3));
    assertThat(events.stream(TestAttemptCompleted.class))
        .containsExactly(new TestAttemptCompleted(attemptId, p.student().id(), "ASSIGNMENT", true));

    // giáo vụ chấm lại được mọi bài
    call(put(path), p.admin(), "{\"points\":5}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.score10").value(10.0));
    call(get("/api/v1/grading/attempts?source=ASSIGNMENT&status=COMPLETED"), p.admin())
        .andExpect(
            jsonPath("$[?(@.attemptId == '" + attemptId + "')]")
                .value(org.hamcrest.Matchers.hasSize(1)));
  }

  private org.springframework.test.web.servlet.ResultActions grade(
      TestUser as, Setup s, String points) throws Exception {
    return call(
        put("/api/v1/attempts/" + s.attemptId() + "/answers/" + s.essay() + "/grade"),
        as,
        "{\"points\":" + points + ",\"comment\":\"Bố cục tốt\"}");
  }
}
