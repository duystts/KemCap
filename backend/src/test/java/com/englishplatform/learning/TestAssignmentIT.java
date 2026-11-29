package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.learning.LearningEvents.TestAssigned;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * T181 (FR-S25, FR-S26, S-US5.2, S-US5.3, M-2, M-3): giao bài, phân quyền, bắt đầu lượt idempotent,
 * nộp trễ, điểm 0–10, hủy lần giao, bài gỡ xuất bản sau khi giao vẫn làm được.
 */
@RecordApplicationEvents
class TestAssignmentIT extends AssignmentTestSupport {

  private String in(Duration d) {
    return clock.instant().plus(d).truncatedTo(ChronoUnit.SECONDS).toString();
  }

  @Test
  void teacherAssignsPublishedTestToOwnStudentAndStudentSeesIt(ApplicationEvents events)
      throws Exception {
    Pair p = pair();
    UUID testId = publishedTest(p.teacher(), "TEACHING", false);
    String due = in(Duration.ofDays(3));

    String created =
        body(
            assign(p.teacher(), testId, p.student().id(), due, true)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.testId").value(testId.toString()))
                .andExpect(jsonPath("$.studentId").value(p.student().id().toString()))
                .andExpect(jsonPath("$.assignedBy").value(p.teacher().id().toString()))
                .andExpect(jsonPath("$.revealAnswers").value(true))
                .andExpect(jsonPath("$.dueAt").value(due))
                .andExpect(jsonPath("$.attemptId").isEmpty())
                .andExpect(jsonPath("$.cancelledAt").isEmpty()));
    UUID id = UUID.fromString(JsonPath.read(created, "$.id"));
    String title = JsonPath.read(created, "$.testTitle");

    Map<String, Object> row =
        supportJdbc.queryForMap(
            "select ta.version_id, t.current_version_id from test_assignment ta"
                + " join test t on t.id = ta.test_id where ta.id = ?",
            id);
    assertThat(row.get("version_id")).isNotNull().isEqualTo(row.get("current_version_id"));
    assertThat(events.stream(TestAssigned.class))
        .containsExactly(new TestAssigned(id, p.student().id(), title, Instant.parse(due)));

    call(get("/api/v1/me/test-assignments"), p.student())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(id.toString()))
        .andExpect(jsonPath("$[0].testTitle").value(title))
        .andExpect(jsonPath("$[0].late").value(false));
    call(get("/api/v1/test-assignments?studentId=" + p.student().id()), p.teacher())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(id.toString()));
    call(get("/api/v1/test-assignments?studentId=" + p.student().id()), p.admin())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));
  }

  @Test
  void teacherCannotAssignToOrListStudentsOfOthers() throws Exception {
    Pair p = pair();
    TestUser other = user(Role.TEACHER);
    UUID testId = publishedTest(other, "TEACHING", false);
    assign(other, testId, p.student().id(), null, false).andExpect(status().isNotFound());
    call(get("/api/v1/test-assignments?studentId=" + p.student().id()), other)
        .andExpect(status().isNotFound());
    // bài riêng của giáo viên khác: 404 với giáo viên phụ trách
    assign(p.teacher(), testId, p.student().id(), null, false).andExpect(status().isNotFound());
    // học viên không giao được
    assign(p.student(), testId, p.student().id(), null, false).andExpect(status().isForbidden());
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from test_assignment where student_id = ?",
                Long.class,
                p.student().id()))
        .isZero();
  }

  @Test
  void adminAssignsLibraryTestToAnyStudentIncludingProspect() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser prospect = createProspect();
    UUID testId = publishedTest(admin, "BOTH", false);
    UUID id = assigned(admin, testId, prospect.id(), null, false);
    call(get("/api/v1/me/test-assignments"), prospect)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(id.toString()))
        .andExpect(jsonPath("$[0].dueAt").isEmpty());
    // giáo viên dùng được bài thư viện đã xuất bản cho học viên mình phụ trách
    Pair p = pair();
    assigned(p.teacher(), testId, p.student().id(), null, false);
  }

  @Test
  void onlyPublishedTeachingOrBothAndRevealOnlyForTeaching() throws Exception {
    Pair p = pair();
    UUID both = publishedTest(p.admin(), "BOTH", false);
    assign(p.teacher(), both, p.student().id(), null, true)
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("REVEAL_NOT_ALLOWED"));

    UUID placement = publishedTest(p.admin(), "PLACEMENT", false);
    assign(p.admin(), placement, p.student().id(), null, false)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

    UUID draft = createTest(p.teacher(), "TEACHING");
    assign(p.teacher(), draft, p.student().id(), null, false).andExpect(status().isBadRequest());

    UUID unpublished = publishedTest(p.teacher(), "TEACHING", false);
    call(post("/api/v1/tests/" + unpublished + "/unpublish"), p.teacher())
        .andExpect(status().isOk());
    assign(p.teacher(), unpublished, p.student().id(), null, false)
        .andExpect(status().isBadRequest());

    UUID teaching = publishedTest(p.teacher(), "TEACHING", false);
    assign(p.teacher(), teaching, p.student().id(), clock.instant().toString(), false)
        .andExpect(status().isBadRequest());
    assign(p.teacher(), teaching, UUID.randomUUID(), null, false).andExpect(status().isNotFound());
  }

  @Test
  void parallelStartsReturnTheSameAttempt() throws Exception {
    Pair p = pair();
    UUID testId = publishedTest(p.teacher(), "TEACHING", false);
    UUID id = assigned(p.teacher(), testId, p.student().id(), null, false);

    List<String[]> results = parallel(2, () -> startAssigned(p.student(), id));
    assertThat(results).extracting(r -> r[0]).containsExactlyInAnyOrder("201", "200");
    assertThat(results)
        .extracting(r -> (String) JsonPath.read(r[1], "$.id"))
        .containsOnly((String) JsonPath.read(results.getFirst()[1], "$.id"));
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from test_attempt where assignment_id = ?", Long.class, id))
        .isEqualTo(1);
    String view = results.getFirst()[1];
    assertThat(JsonPath.<String>read(view, "$.source")).isEqualTo("ASSIGNMENT");
    assertThat(JsonPath.<String>read(view, "$.deadlineAt")).isNotBlank();
    for (String key : List.of("correct", "correctOptionIds", "explanation", "rubric")) {
      assertThat(JsonPath.<List<Object>>read(view, "$.." + key)).as(key).isEmpty();
    }

    // học viên khác và lần giao không tồn tại: 404
    startAssigned(user(Role.STUDENT), id).andExpect(status().isNotFound());
    startAssigned(p.student(), UUID.randomUUID()).andExpect(status().isNotFound());
  }

  @Test
  void lateSubmissionIsAcceptedAndFlaggedAndScore10RoundsToOneDecimal() throws Exception {
    Pair p = pair();
    UUID testId = publishedTest(p.teacher(), "TEACHING", true);
    UUID id = assigned(p.teacher(), testId, p.student().id(), in(Duration.ofMinutes(10)), false);
    UUID attemptId = started(p.student(), id);
    answerAllCorrectly(p.student(), attemptId);
    String essay = questions(attempt(p.student(), attemptId), "ESSAY").getFirst();

    clock.set(clock.instant().plus(Duration.ofMinutes(20)));
    submit(p.student(), attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.late").value(true))
        .andExpect(jsonPath("$.status").value("AWAITING_GRADING"))
        .andExpect(jsonPath("$.score10").isEmpty());

    // 4 điểm trắc nghiệm + 2,5 tự luận = 6,5 / 9 = 7,22… → 7,2
    call(
            put("/api/v1/attempts/" + attemptId + "/answers/" + essay + "/grade"),
            p.teacher(),
            "{\"points\":2.5,\"comment\":\"Cần thêm ví dụ\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    assertThat(
            supportJdbc.queryForObject(
                "select score10 from test_attempt where id = ?", BigDecimal.class, attemptId))
        .isEqualByComparingTo("7.2");
    call(get("/api/v1/attempts/" + attemptId), p.student())
        .andExpect(jsonPath("$.score10").value(7.2))
        .andExpect(jsonPath("$.late").value(true));
    call(get("/api/v1/me/test-assignments"), p.student())
        .andExpect(jsonPath("$[0].attemptId").value(attemptId.toString()))
        .andExpect(jsonPath("$[0].attemptStatus").value("COMPLETED"))
        .andExpect(jsonPath("$[0].late").value(true))
        .andExpect(jsonPath("$[0].score10").value(7.2));

    // lượt đã nộp: bắt đầu lại → 409 kèm id lượt
    startAssigned(p.student(), id)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ATTEMPT_CLOSED"))
        .andExpect(jsonPath("$.attemptId").value(attemptId.toString()));
  }

  @Test
  void onTimeSubmissionIsNotLateAndChoiceOnlyTestHasScore10Immediately() throws Exception {
    Pair p = pair();
    UUID testId = publishedTest(p.teacher(), "TEACHING", false);
    UUID id = assigned(p.teacher(), testId, p.student().id(), in(Duration.ofHours(1)), false);
    UUID attemptId = started(p.student(), id);
    String json = attempt(p.student(), attemptId);
    // đúng câu một đáp án (1) và đọc hiểu (1), sai câu nhiều đáp án (2): 2 / 4 → 5,0
    for (String q : questions(json, "SINGLE_CHOICE")) {
      choose(p.student(), attemptId, q, correctOption(q));
    }
    for (String q : questions(json, "MULTI_CHOICE")) {
      choose(p.student(), attemptId, q, wrongOption(q));
    }
    submit(p.student(), attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.late").value(false))
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.score10").value(5.0));
  }

  @Test
  void cancelOnlyBeforeAnAttemptAndOnlyByAssignerOrAdmin() throws Exception {
    Pair p = pair();
    TestUser other = user(Role.TEACHER);
    UUID testId = publishedTest(p.teacher(), "TEACHING", false);
    UUID open = assigned(p.teacher(), testId, p.student().id(), null, false);
    UUID taken = assigned(p.teacher(), testId, p.student().id(), null, false);
    started(p.student(), taken);

    call(delete("/api/v1/test-assignments/" + open), other).andExpect(status().isNotFound());
    call(delete("/api/v1/test-assignments/" + open), p.student()).andExpect(status().isForbidden());
    call(delete("/api/v1/test-assignments/" + open), p.teacher()).andExpect(status().isNoContent());
    assertThat(
            supportJdbc.queryForObject(
                "select cancelled_at from test_assignment where id = ?", Instant.class, open))
        .isNotNull();
    startAssigned(p.student(), open).andExpect(status().isNotFound());
    call(get("/api/v1/me/test-assignments"), p.student())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(taken.toString()));
    // giáo vụ/giáo viên vẫn thấy lần đã hủy
    call(get("/api/v1/test-assignments?studentId=" + p.student().id()), p.admin())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[?(@.id == '" + open + "')].cancelledAt").isNotEmpty());

    call(delete("/api/v1/test-assignments/" + taken), p.admin())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
  }

  /**
   * Review U8 F3 (constitution: giáo viên chỉ truy cập học viên được phân công, FR-S32): đổi giáo
   * viên xong, giáo viên cũ (người giao) không hủy được lần giao của học viên cũ → 404; giáo vụ vẫn
   * hủy được.
   */
  @Test
  void formerTeacherCannotCancelAfterTeacherChange() throws Exception {
    Pair p = pair();
    TestUser newTeacher = user(Role.TEACHER);
    UUID testId = publishedTest(p.teacher(), "TEACHING", false);
    UUID open = assigned(p.teacher(), testId, p.student().id(), null, false);
    UUID second = assigned(p.teacher(), testId, p.student().id(), null, false);

    call(
            put("/api/v1/students/" + p.student().id() + "/teacher"),
            p.admin(),
            "{\"teacherId\":\"" + newTeacher.id() + "\",\"reason\":\"Đổi lịch dạy\"}")
        .andExpect(status().isOk());

    call(delete("/api/v1/test-assignments/" + open), p.teacher()).andExpect(status().isNotFound());
    assertThat(
            supportJdbc.queryForObject(
                "select cancelled_at from test_assignment where id = ?", Instant.class, open))
        .isNull();
    // giáo viên mới không phải người giao → 404; giáo vụ hủy được
    call(delete("/api/v1/test-assignments/" + second), newTeacher).andExpect(status().isNotFound());
    call(delete("/api/v1/test-assignments/" + open), p.admin()).andExpect(status().isNoContent());
  }

  @Test
  void unpublishedAfterAssigningStillWorkable() throws Exception {
    Pair p = pair();
    UUID testId = publishedTest(p.teacher(), "TEACHING", false);
    UUID id = assigned(p.teacher(), testId, p.student().id(), null, false);
    call(post("/api/v1/tests/" + testId + "/unpublish"), p.teacher()).andExpect(status().isOk());

    UUID attemptId = started(p.student(), id);
    answerAllCorrectly(p.student(), attemptId);
    submit(p.student(), attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.score10").value(10.0));
  }
}
