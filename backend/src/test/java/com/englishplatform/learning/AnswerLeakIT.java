package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * T110, T232 (NFR-SEC-03, NFR-SEC-14, SC-S05, FR-S20): không phản hồi nào tới người làm bài test
 * đầu vào chứa khóa đáp án đúng, giải thích hay hướng dẫn chấm — kể cả sau khi đã chấm xong.
 */
class AnswerLeakIT extends AssignmentTestSupport {

  private static final List<String> FORBIDDEN =
      List.of("correct", "correctOptionIds", "explanation", "rubric");

  private final List<String> bodies = new ArrayList<>();

  private ResultActions collect(ResultActions r) throws Exception {
    String b = body(r);
    if (!b.isBlank()) {
      bodies.add(b);
    }
    return r;
  }

  @Test
  void noPlacementResponseEverContainsAnswerKeys() throws Exception {
    Placement p = placement(true, true, 30);
    TestUser student = createProspect();

    collect(call(get("/api/v1/placement"), student).andExpect(status().isOk()));
    String started =
        body(
            collect(
                call(post("/api/v1/placement/attempts"), student).andExpect(status().isCreated())));
    UUID attemptId = UUID.fromString(JsonPath.read(started, "$.id"));
    // gọi lại: trả lượt đang mở
    collect(call(post("/api/v1/placement/attempts"), student).andExpect(status().isOk()));
    String open =
        body(
            collect(
                call(get("/api/v1/attempts/" + attemptId), student).andExpect(status().isOk())));

    for (String q : questions(open, "SINGLE_CHOICE")) {
      collect(choose(student, attemptId, q, wrongOption(q)).andExpect(status().isNoContent()));
    }
    String essay = questions(open, "ESSAY").getFirst();
    collect(
        answer(student, attemptId, essay, "{\"textAnswer\":\"I live with my parents.\"}")
            .andExpect(status().isNoContent()));
    String group = JsonPath.<List<String>>read(open, "$.plays[*].groupId").getFirst();
    collect(
        call(post("/api/v1/attempts/" + attemptId + "/groups/" + group + "/play"), student)
            .andExpect(status().isOk()));
    String firstQ = allQuestions(open).getFirst();
    collect(
        call(
                put("/api/v1/attempts/" + attemptId + "/questions/" + firstQ + "/unknown-words"),
                student,
                "{\"words\":[\"teacher\"]}")
            .andExpect(status().isOk()));
    collect(
        call(post("/api/v1/attempts/" + attemptId + "/audio-issue"), student)
            .andExpect(status().isNoContent()));

    collect(submit(student, attemptId).andExpect(status().isOk()));
    collect(call(get("/api/v1/attempts/" + attemptId), student).andExpect(status().isOk()));

    // chấm xong tự luận → COMPLETED: kết quả cuối vẫn không lộ đáp án
    call(
            put("/api/v1/attempts/" + attemptId + "/answers/" + essay + "/grade"),
            p.admin(),
            "{\"points\":4,\"comment\":\"Tốt\"}")
        .andExpect(status().isOk());
    String completed =
        body(
            collect(
                call(get("/api/v1/attempts/" + attemptId), student).andExpect(status().isOk())));
    assertThat(JsonPath.<String>read(completed, "$.status")).isEqualTo("COMPLETED");
    collect(
        call(
                put("/api/v1/attempts/" + attemptId + "/questions/" + firstQ + "/unknown-words"),
                student,
                "{\"words\":[\"teacher\",\"she\"]}")
            .andExpect(status().isOk()));
    collect(call(get("/api/v1/me/attempts"), student).andExpect(status().isOk()));
    collect(call(get("/api/v1/me/attempts?source=PLACEMENT"), student).andExpect(status().isOk()));
    collect(
        call(get("/api/v1/students/" + student.id() + "/proficiency"), student)
            .andExpect(status().isOk()));

    assertThat(bodies).hasSizeGreaterThanOrEqualTo(12);
    for (String b : bodies) {
      for (String key : FORBIDDEN) {
        assertThat(JsonPath.<List<Object>>read(b, "$.." + key))
            .as("khóa '%s' trong %s", key, b)
            .isEmpty();
      }
    }
    // chẩn đoán có cấu trúc nhưng không có đúng/sai từng câu
    assertThat(JsonPath.<Object>read(completed, "$.diagnosis")).isNotNull();
    assertThat(JsonPath.<List<Object>>read(completed, "$.diagnosis..questionId")).isEmpty();
    // điểm từng câu trắc nghiệm của test đầu vào cũng lộ đúng/sai → chỉ câu tự luận có điểm
    List<Object> choicePoints =
        JsonPath.read(completed, "$.answers[?(@.yourAnswer.textAnswer == null)].points");
    assertThat(choicePoints).allMatch(pts -> pts == null);
  }

  /**
   * T182 (U8, NFR-SEC-03, M-19): bài được giao chỉ lộ đáp án đúng và giải thích khi lần giao cho
   * xem đáp án và lượt đã {@code COMPLETED}; hướng dẫn chấm không bao giờ trả cho học viên.
   */
  @Test
  void assignmentRevealsAnswersOnlyWhenAllowedAndCompleted() throws Exception {
    Pair p = pair();
    UUID testId = publishedTest(p.teacher(), "TEACHING", true);
    UUID revealed = assigned(p.teacher(), testId, p.student().id(), null, true);
    UUID hidden = assigned(p.teacher(), testId, p.student().id(), null, false);

    UUID shownAttempt = completeWithEssay(p, revealed);
    UUID hiddenAttempt = completeWithEssay(p, hidden);

    // trước khi COMPLETED (đang làm, chờ chấm) không có khóa nào bị cấm
    for (String b : bodies) {
      for (String key : FORBIDDEN) {
        assertThat(JsonPath.<List<Object>>read(b, "$.." + key))
            .as("khóa '%s' trong %s", key, b)
            .isEmpty();
      }
    }

    String shown =
        body(call(get("/api/v1/attempts/" + shownAttempt), p.student()).andExpect(status().isOk()));
    assertThat(JsonPath.<String>read(shown, "$.status")).isEqualTo("COMPLETED");
    String choice = questions(shown, "SINGLE_CHOICE").getFirst();
    assertThat(
            JsonPath.<List<List<String>>>read(
                shown, "$.answers[?(@.questionId == '" + choice + "')].correctOptionIds"))
        .containsExactly(List.of(correctOption(choice).toString()));
    assertThat(
            JsonPath.<List<String>>read(
                shown, "$.answers[?(@.questionId == '" + choice + "')].explanation"))
        .containsExactly("Động từ to be");
    assertThat(JsonPath.<List<Object>>read(shown, "$..rubric")).isEmpty();
    assertThat(JsonPath.<List<Object>>read(shown, "$..correct")).isEmpty();

    String notShown =
        body(
            call(get("/api/v1/attempts/" + hiddenAttempt), p.student()).andExpect(status().isOk()));
    assertThat(JsonPath.<String>read(notShown, "$.status")).isEqualTo("COMPLETED");
    for (String key : FORBIDDEN) {
      assertThat(JsonPath.<List<Object>>read(notShown, "$.." + key)).as(key).isEmpty();
    }
    for (String b :
        List.of(
            body(call(get("/api/v1/me/test-assignments"), p.student())),
            body(call(get("/api/v1/me/attempts?source=ASSIGNMENT"), p.student())))) {
      for (String key : List.of("correct", "correctOptionIds", "explanation", "rubric")) {
        assertThat(JsonPath.<List<Object>>read(b, "$.." + key)).as(key).isEmpty();
      }
    }
  }

  /**
   * Review U8 F1 (M-2, SC-S05): bài mục đích Cả hai được giao (có thể chính là bài test đầu vào
   * công khai) không trả điểm từng câu trắc nghiệm — biết câu nào đúng là suy ra đáp án — ở cả phản
   * hồi nộp bài và {@code GET /attempts/{id}}, trước và sau khi chấm xong. Điểm theo kỹ năng,
   * {@code score10} và điểm câu tự luận vẫn có.
   */
  @Test
  void bothPurposeAssignmentNeverReturnsPerQuestionChoicePoints() throws Exception {
    Pair p = pair();
    UUID testId = publishedTest(p.teacher(), "BOTH", true);
    UUID assignmentId = assigned(p.teacher(), testId, p.student().id(), null, false);
    String started = body(startAssigned(p.student(), assignmentId).andExpect(status().isCreated()));
    UUID attemptId = UUID.fromString(JsonPath.read(started, "$.id"));
    answerAllCorrectly(p.student(), attemptId);
    List<String> choices = new ArrayList<>(questions(started, "SINGLE_CHOICE"));
    choices.addAll(questions(started, "MULTI_CHOICE"));
    assertThat(choices).isNotEmpty();

    String submitted = body(submit(p.student(), attemptId).andExpect(status().isOk()));
    String awaiting =
        body(call(get("/api/v1/attempts/" + attemptId), p.student()).andExpect(status().isOk()));
    assertThat(JsonPath.<String>read(awaiting, "$.status")).isEqualTo("AWAITING_GRADING");

    String essay = questions(started, "ESSAY").getFirst();
    call(
            put("/api/v1/attempts/" + attemptId + "/answers/" + essay + "/grade"),
            p.teacher(),
            "{\"points\":4,\"comment\":\"Tốt\"}")
        .andExpect(status().isOk());
    String completed =
        body(call(get("/api/v1/attempts/" + attemptId), p.student()).andExpect(status().isOk()));
    assertThat(JsonPath.<String>read(completed, "$.status")).isEqualTo("COMPLETED");

    for (String b : List.of(submitted, awaiting, completed)) {
      for (String q : choices) {
        assertThat(
                JsonPath.<List<Object>>read(b, "$.answers[?(@.questionId == '" + q + "')].points"))
            .as("điểm câu %s trong %s", q, b)
            .allMatch(pts -> pts == null);
      }
      for (String key : FORBIDDEN) {
        assertThat(JsonPath.<List<Object>>read(b, "$.." + key)).as(key).isEmpty();
      }
    }
    // điểm câu tự luận, điểm theo kỹ năng và thang 10 vẫn có
    assertThat(
            JsonPath.<List<Number>>read(
                completed, "$.answers[?(@.questionId == '" + essay + "')].points"))
        .singleElement()
        .satisfies(pts -> assertThat(pts.doubleValue()).isEqualTo(4.0));
    assertThat(JsonPath.<List<Object>>read(completed, "$.skills[*].earned")).isNotEmpty();
    assertThat(JsonPath.<Object>read(completed, "$.score10")).isNotNull();
  }

  /** Bắt đầu, trả lời, nộp (chờ chấm), rồi giáo viên chấm tự luận → COMPLETED. */
  private UUID completeWithEssay(Pair p, UUID assignmentId) throws Exception {
    String started =
        body(collect(startAssigned(p.student(), assignmentId).andExpect(status().isCreated())));
    UUID attemptId = UUID.fromString(JsonPath.read(started, "$.id"));
    answerAllCorrectly(p.student(), attemptId);
    collect(call(get("/api/v1/attempts/" + attemptId), p.student()).andExpect(status().isOk()));
    collect(
        submit(p.student(), attemptId)
            .andExpect(status().isOk())
            .andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                        "$.status")
                    .value("AWAITING_GRADING")));
    collect(call(get("/api/v1/attempts/" + attemptId), p.student()).andExpect(status().isOk()));
    String essay = questions(started, "ESSAY").getFirst();
    call(
            put("/api/v1/attempts/" + attemptId + "/answers/" + essay + "/grade"),
            p.teacher(),
            "{\"points\":4,\"comment\":\"Tốt\"}")
        .andExpect(status().isOk());
    return attemptId;
  }
}
