package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * T108: đồng hồ server, khoảng ân hạn 30 s, mở lại lượt quá hạn thì tự nộp (NFR-REL-02, PERF-07).
 */
class AttemptClockIT extends AttemptTestSupport {

  @Test
  void deadlineIsStartPlusDurationAndViewHasServerNowAndSavedAnswers() throws Exception {
    placement(false, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String json = attempt(student, attemptId);

    Instant started = Instant.parse(JsonPath.read(json, "$.startedAt"));
    Instant deadline = Instant.parse(JsonPath.read(json, "$.deadlineAt"));
    assertThat(deadline).isEqualTo(started.plus(Duration.ofMinutes(20)));
    assertThat(Instant.parse(JsonPath.<String>read(json, "$.serverNow")))
        .isBetween(started, started.plusSeconds(60));
    assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("IN_PROGRESS");

    String q = questions(json, "SINGLE_CHOICE").getFirst();
    UUID option = wrongOption(q);
    choose(student, attemptId, q, option).andExpect(status().isNoContent());

    call(get("/api/v1/attempts/" + attemptId), student)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.answers.length()").value(1))
        .andExpect(jsonPath("$.answers[0].questionId").value(q))
        .andExpect(jsonPath("$.answers[0].selectedOptionIds[0]").value(option.toString()));
  }

  @Test
  void savingIsAcceptedWithinGraceAndRejectedAfter() throws Exception {
    placement(false, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String json = attempt(student, attemptId);
    Instant deadline = Instant.parse(JsonPath.read(json, "$.deadlineAt"));
    List<String> qs = questions(json, "SINGLE_CHOICE");

    clock.set(deadline.plusSeconds(29));
    choose(student, attemptId, qs.getFirst(), correctOption(qs.getFirst()))
        .andExpect(status().isNoContent());

    clock.set(deadline.plusSeconds(31));
    choose(student, attemptId, qs.get(1), correctOption(qs.get(1)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ATTEMPT_CLOSED"));
  }

  @Test
  void reopeningExpiredAttemptSubmitsItImmediately() throws Exception {
    placement(false, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String json = attempt(student, attemptId);
    Instant deadline = Instant.parse(JsonPath.read(json, "$.deadlineAt"));
    String q = questions(json, "SINGLE_CHOICE").getFirst();
    choose(student, attemptId, q, correctOption(q)).andExpect(status().isNoContent());

    clock.set(deadline.plusSeconds(31));
    call(get("/api/v1/attempts/" + attemptId), student)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.autoSubmitted").value(true))
        // test đầu vào không trả điểm từng câu trắc nghiệm (FR-S20) → kiểm tổng điểm
        .andExpect(jsonPath("$.score").value(1.0));
  }

  /**
   * Review B3b F11: người không có quyền mở lượt quá hạn của người khác nhận 404 và không kích được
   * việc tự nộp (kiểm quyền trước {@code submitIfExpired}).
   */
  @Test
  void strangerOpeningExpiredAttemptGets404WithoutSubmittingIt() throws Exception {
    placement(false, false, 20);
    TestUser student = createProspect();
    TestUser stranger = createProspect();
    UUID attemptId = start(student);
    Instant deadline = Instant.parse(JsonPath.read(attempt(student, attemptId), "$.deadlineAt"));

    clock.set(deadline.plusSeconds(31));
    call(get("/api/v1/attempts/" + attemptId), stranger).andExpect(status().isNotFound());
    assertThat(
            supportJdbc.queryForObject(
                "select status from test_attempt where id = ?", String.class, attemptId))
        .isEqualTo("IN_PROGRESS");

    call(get("/api/v1/attempts/" + attemptId), student)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
  }
}
