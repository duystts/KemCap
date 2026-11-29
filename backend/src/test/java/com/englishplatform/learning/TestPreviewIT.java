package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Xem trước và chấm thử (FR-S11, S-US2.8, NFR-SEC-03, nfr P-5): đề không có đáp án/giải thích/
 * hướng dẫn chấm; chấm thử không ghi bản ghi nào.
 */
class TestPreviewIT extends TestAuthoringSupport {

  private static final Pattern LEAK =
      Pattern.compile("\"(correct|correctOptionIds|explanation|rubric)\"");

  private static final List<String> TABLES =
      List.of(
          "test",
          "test_version",
          "test_group",
          "test_question",
          "test_option",
          "test_audio_asset",
          "placement_setting");

  @Autowired JdbcTemplate jdbc;

  TestUser admin;
  UUID testId;

  @BeforeEach
  void setUp() throws Exception {
    admin = user(Role.ADMIN);
    testId = createTest(admin, "PLACEMENT");
    saveDraft(admin, testId, validDraft(uploadAudio(admin)));
  }

  @Test
  void previewHasNoAnswerKeys() throws Exception {
    String body =
        call(post("/api/v1/tests/" + testId + "/preview"), admin)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.durationMinutes").value(30))
            .andExpect(jsonPath("$.groups.length()").value(5))
            .andExpect(jsonPath("$.groups[0].questions[0].options.length()").value(3))
            .andExpect(jsonPath("$.groups[0].questions[0].options[0].text").value("is"))
            .andExpect(jsonPath("$.groups[3].audioAssetId").isNotEmpty())
            .andExpect(jsonPath("$.groups[4].passage").value("Tom lives in Hanoi."))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(LEAK.matcher(body).find()).as(body).isFalse();
    assertThat(body).doesNotContain("Động từ to be", "Ngữ pháp, từ vựng");
  }

  @Test
  void previewScoreGradesChoicesAndWritesNothing() throws Exception {
    String draft =
        call(get("/api/v1/tests/" + testId + "/draft"), admin)
            .andReturn()
            .getResponse()
            .getContentAsString();
    String q1 = JsonPath.read(draft, "$.groups[0].questions[0].id");
    String q1Correct = JsonPath.read(draft, "$.groups[0].questions[0].options[0].id");
    String q2 = JsonPath.read(draft, "$.groups[1].questions[0].id");
    String q2Opt0 = JsonPath.read(draft, "$.groups[1].questions[0].options[0].id");
    String q2Opt2 = JsonPath.read(draft, "$.groups[1].questions[0].options[2].id");
    String essay = JsonPath.read(draft, "$.groups[2].questions[0].id");

    Map<String, Long> before = counts();
    String answers =
        """
        {"answers":[
          {"questionId":"%s","selectedOptionIds":["%s"]},
          {"questionId":"%s","selectedOptionIds":["%s","%s"]},
          {"questionId":"%s","textAnswer":"My family is big."}]}
        """
            .formatted(q1, q1Correct, q2, q2Opt0, q2Opt2, essay);
    String body =
        call(post("/api/v1/tests/" + testId + "/preview/score"), admin, answers)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.score").value(3))
            .andExpect(jsonPath("$.maxScore").value(10))
            // T248: cùng Diagnosis như chấm thật — mọi câu gán A2 nên mức theo nhãn câu (kỹ năng
            // đạt ≥ 70 % ở A2 thì A2), không theo bảng ngưỡng (bảng ngưỡng sẽ cho C2 / A1)
            .andExpect(jsonPath("$.skills[?(@.skill=='GRAMMAR_VOCAB')].cefr").value("A2"))
            .andExpect(jsonPath("$.skills[?(@.skill=='WRITING')].pending").value(true))
            .andExpect(jsonPath("$.skills[?(@.skill=='LISTENING')].cefr").value("BELOW_A1"))
            // chung: câu A2 đã chấm được 3/5 = 60 % < 70 % → dưới A1
            .andExpect(jsonPath("$.overallCefr").value("BELOW_A1"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<Object> essayPoints =
        JsonPath.read(body, "$.answers[?(@.questionId=='" + essay + "')].points");
    assertThat(essayPoints).hasSize(1).containsOnlyNulls();
    assertThat(LEAK.matcher(body).find()).as(body).isFalse();
    assertThat(counts()).isEqualTo(before);
  }

  @Test
  void otherTeacherCannotPreview() throws Exception {
    TestUser teacher = user(Role.TEACHER);
    UUID mine = createTest(teacher, "TEACHING");
    call(post("/api/v1/tests/" + mine + "/preview"), user(Role.TEACHER))
        .andExpect(status().isNotFound());
    call(post("/api/v1/tests/" + mine + "/preview"), teacher).andExpect(status().isOk());
  }

  private Map<String, Long> counts() {
    Map<String, Long> result = new java.util.LinkedHashMap<>();
    for (String table : TABLES) {
      result.put(table, jdbc.queryForObject("select count(*) from " + table, Long.class));
      result.put(
          table + ".updated",
          jdbc.queryForObject("select coalesce(sum(version), 0) from " + table, Long.class));
    }
    return result;
  }
}
