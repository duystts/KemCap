package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.enrollment.EnrollmentService;
import com.englishplatform.identity.Role;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * T115 (R-06, FR-S19): hồ sơ năng lực có khối {@code preliminary} từ lượt test đầu vào gần nhất đã
 * nộp; đánh giá chính thức vẫn là "hiện tại"; giáo viên phụ trách đọc được.
 */
class PreliminaryProficiencyIT extends AttemptTestSupport {

  @Autowired CourseService courseService;
  @Autowired EnrollmentService enrollmentService;
  @Autowired EnrollmentApi enrollmentApi;
  @Autowired PlatformTransactionManager txManager;

  @Test
  void preliminaryComesFromLatestSubmittedPlacementAndOfficialStaysCurrent() throws Exception {
    Placement p = placement(true, false, 30);
    TestUser teacher = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    UUID courseId =
        courseService
            .createCourse("Khóa " + UUID.randomUUID().toString().substring(0, 8), null)
            .getId();
    CoursePackage pkg =
        courseService.createPackage(
            courseId, new CourseService.PackageSpec("Gói", 12, 45, 90, 1_000_000));
    UUID enrollment =
        enrollmentService
            .create(student.id(), pkg.getId(), teacher.id(), null, p.admin().id())
            .getId();
    new TransactionTemplate(txManager)
        .executeWithoutResult(s -> enrollmentApi.activateOnFirstPayment(enrollment));

    String path = "/api/v1/students/" + student.id() + "/proficiency";
    call(get(path), student)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.preliminary").isEmpty());

    UUID attemptId = start(student);
    // lượt đang làm chưa phải kết quả
    call(get(path), student).andExpect(jsonPath("$.preliminary").isEmpty());
    answerAllCorrectly(student, attemptId);
    submit(student, attemptId).andExpect(status().isOk());

    call(
            post("/api/v1/students/" + student.id() + "/assessments"),
            teacher,
            "{\"type\":\"PLACEMENT\",\"listening\":\"A2\",\"speaking\":\"A2\",\"reading\":\"B1\","
                + "\"writing\":\"A2\",\"grammarVocab\":\"B1\"}")
        .andExpect(status().isCreated());

    for (TestUser reader : List.of(student, teacher, p.admin())) {
      String body = body(call(get(path), reader).andExpect(status().isOk()));
      assertThat(JsonPath.<String>read(body, "$.current.type")).isEqualTo("PLACEMENT");
      assertThat(JsonPath.<String>read(body, "$.preliminary.attemptId"))
          .isEqualTo(attemptId.toString());
      assertThat(JsonPath.<String>read(body, "$.preliminary.submittedAt")).isNotBlank();
      assertThat(JsonPath.<List<String>>read(body, "$.preliminary.skills[*].skill"))
          .containsExactly("READING", "WRITING", "GRAMMAR_VOCAB");
      assertThat(
              JsonPath.<List<Boolean>>read(
                  body, "$.preliminary.skills[?(@.skill == 'WRITING')].pending"))
          .containsExactly(true);
      assertThat(
              JsonPath.<List<String>>read(
                  body, "$.preliminary.skills[?(@.skill == 'READING')].cefr"))
          .containsExactly("A2");
      assertThat(JsonPath.<List<Object>>read(body, "$.preliminary.weakTopics")).isEmpty();
      assertThat(JsonPath.<String>read(body, "$.preliminary.vocabLevel")).isNotNull();
    }

    // giáo viên không phụ trách: 404 như hồ sơ năng lực của 001
    call(get(path), user(Role.TEACHER)).andExpect(status().isNotFound());

    // Review B3b F3/F4: giáo viên phụ trách xem bài làm và chẩn đoán, nhưng không thấy hướng dẫn
    // chấm (chỉ giáo vụ hoặc người được giao chấm thấy, FR-S09(c))
    String staffView = body(call(get("/api/v1/attempts/" + attemptId), teacher));
    assertThat(JsonPath.<List<Object>>read(staffView, "$.essays[*].rubric"))
        .hasSize(1)
        .containsOnlyNulls();
    assertThat(JsonPath.<List<Object>>read(staffView, "$.result.diagnosis.knowledge")).isNotEmpty();
    assertThat(JsonPath.<List<Object>>read(staffView, "$.result.answers")).isNotEmpty();
    String adminView = body(call(get("/api/v1/attempts/" + attemptId), p.admin()));
    assertThat(JsonPath.<String>read(adminView, "$.essays[0].rubric"))
        .isEqualTo("Ngữ pháp, từ vựng");
  }
}
