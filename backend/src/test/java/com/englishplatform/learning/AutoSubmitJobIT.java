package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.learning.internal.test.jobs.AutoSubmitJob;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** T109: job tự nộp lượt quá {@code deadline + 30 s}, chạy lại không chấm lại (NFR-REL-04). */
class AutoSubmitJobIT extends AttemptTestSupport {

  @Autowired AutoSubmitJob job;

  private Map<String, Object> row(UUID attemptId) {
    return supportJdbc.queryForMap(
        "select status, auto_submitted, score, submitted_at from test_attempt where id = ?",
        attemptId);
  }

  @Test
  void jobSubmitsExpiredAttemptOnceAndScoresChoices() throws Exception {
    placement(false, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String json = attempt(student, attemptId);
    Instant deadline = Instant.parse(JsonPath.read(json, "$.deadlineAt"));
    String q = questions(json, "SINGLE_CHOICE").getFirst();
    choose(student, attemptId, q, correctOption(q)).andExpect(status().isNoContent());

    clock.set(deadline.plusSeconds(29));
    job.run();
    assertThat(row(attemptId).get("status")).isEqualTo("IN_PROGRESS");

    clock.set(deadline.plusSeconds(31));
    job.run();
    Map<String, Object> first = row(attemptId);
    assertThat(first.get("status")).isEqualTo("COMPLETED");
    assertThat(first.get("auto_submitted")).isEqualTo(true);
    assertThat((BigDecimal) first.get("score")).isEqualByComparingTo("1");

    clock.set(deadline.plusSeconds(120));
    job.run();
    Map<String, Object> second = row(attemptId);
    assertThat((BigDecimal) second.get("score")).isEqualByComparingTo("1");
    assertThat(second.get("submitted_at")).isEqualTo(first.get("submitted_at"));
  }

  @Test
  void attemptWithEssayWaitsForGradingAfterAutoSubmit() throws Exception {
    placement(true, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String json = attempt(student, attemptId);
    Instant deadline = Instant.parse(JsonPath.read(json, "$.deadlineAt"));
    answer(
            student,
            attemptId,
            questions(json, "ESSAY").getFirst(),
            "{\"textAnswer\":\"We are five.\"}")
        .andExpect(status().isNoContent());

    clock.set(deadline.plusSeconds(31));
    job.run();
    assertThat(row(attemptId).get("status")).isEqualTo("AWAITING_GRADING");
  }
}
