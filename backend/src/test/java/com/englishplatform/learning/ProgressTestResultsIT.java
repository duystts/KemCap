package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * T184 (FR-S26, S-US5.5 AC4): trang tiến bộ có {@code testResults} gồm các lượt bài được giao đã
 * {@code COMPLETED} (tên bài, ngày nộp, điểm 0–10, trễ); lượt đang làm, chờ chấm và test đầu vào
 * không có; giáo viên không phụ trách 404.
 */
class ProgressTestResultsIT extends AssignmentTestSupport {

  @Test
  void progressListsOnlyCompletedAssignmentResults() throws Exception {
    Pair p = pair();
    UUID choiceOnly = publishedTest(p.teacher(), "TEACHING", false);
    UUID withEssay = publishedTest(p.teacher(), "TEACHING", true);
    UUID untouched = publishedTest(p.teacher(), "BOTH", false);

    // hoàn tất ngay (chỉ trắc nghiệm), nộp trễ
    UUID done =
        assigned(
            p.teacher(),
            choiceOnly,
            p.student().id(),
            clock.instant().plus(Duration.ofMinutes(5)).toString(),
            false);
    UUID doneAttempt = started(p.student(), done);
    answerAllCorrectly(p.student(), doneAttempt);
    clock.set(clock.instant().plus(Duration.ofMinutes(10)));
    submit(p.student(), doneAttempt).andExpect(status().isOk());

    // chờ chấm tự luận: chưa có trong tiến bộ
    UUID waiting = assigned(p.teacher(), withEssay, p.student().id(), null, false);
    UUID waitingAttempt = started(p.student(), waiting);
    answerAllCorrectly(p.student(), waitingAttempt);
    submit(p.student(), waitingAttempt).andExpect(status().isOk());

    // đang làm và chưa làm: không có
    started(p.student(), assigned(p.teacher(), untouched, p.student().id(), null, false));
    assigned(p.teacher(), untouched, p.student().id(), null, false);

    String path = "/api/v1/students/" + p.student().id() + "/progress";
    for (TestUser reader : List.of(p.student(), p.teacher(), p.admin())) {
      String body = body(call(get(path), reader).andExpect(status().isOk()));
      assertThat(JsonPath.<List<String>>read(body, "$.testResults[*].assignmentId"))
          .as("người đọc %s", reader.role())
          .containsExactly(done.toString());
      assertThat(JsonPath.<String>read(body, "$.testResults[0].title")).isNotBlank();
      assertThat(JsonPath.<String>read(body, "$.testResults[0].submittedAt")).isNotBlank();
      assertThat(JsonPath.<Double>read(body, "$.testResults[0].score10")).isEqualTo(10.0);
      assertThat(JsonPath.<Boolean>read(body, "$.testResults[0].late")).isTrue();
    }

    call(get(path), user(Role.TEACHER)).andExpect(status().isNotFound());
    call(get(path), user(Role.STUDENT)).andExpect(status().isNotFound());
  }

  @Test
  void studentWithoutAssignmentsHasEmptyTestResults() throws Exception {
    TestUser student = user(Role.STUDENT);
    String body =
        body(
            call(get("/api/v1/students/" + student.id() + "/progress"), student)
                .andExpect(status().isOk()));
    assertThat(JsonPath.<List<Object>>read(body, "$.testResults")).isEmpty();
  }
}
