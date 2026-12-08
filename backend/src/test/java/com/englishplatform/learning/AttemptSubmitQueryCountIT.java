package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.learning.internal.path.draft.PathDraftListener;
import com.englishplatform.learning.internal.test.vocab.VocabService;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * T114 (NFR-PERF-01): nộp bài 60 câu đã trả lời đủ chạy ≤ 10 câu SQL qua Hibernate (tính cả 2 câu
 * kiểm tài khoản/đồng ý của bộ lọc bảo mật có ở mọi request). Bản ghi event của Spring Modulith đi
 * qua JDBC riêng nên không nằm trong số đếm.
 *
 * <p>003 P-2: bộ sinh bản nháp lộ trình nghe {@code TestAttemptCompleted} bất đồng bộ và có thể
 * chạy chen vào lúc đếm (thống kê Hibernate là toàn cục) → thay bằng mock để chỉ đếm phần nộp bài.
 */
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class AttemptSubmitQueryCountIT extends AttemptTestSupport {

  @Autowired EntityManagerFactory emf;
  @Autowired VocabService vocab;
  @MockitoBean PathDraftListener pathDraftListener;

  private String sixtyQuestionDraft(UUID topic) {
    return IntStream.range(0, 60)
        .mapToObj(
            i ->
                "{\"kind\":\"SINGLE\",\"questions\":[{\"level\":\""
                    + (i % 2 == 0 ? "A1" : "A2")
                    + "\",\"knowledge\":\"GRAMMAR\",\"topicIds\":[\""
                    + topic
                    + "\"],\"type\":\"SINGLE_CHOICE\",\"prompt\":\"Question "
                    + i
                    + ": she ___ happy.\",\"skill\":\"GRAMMAR_VOCAB\",\"points\":1,"
                    + "\"options\":[{\"text\":\"is\",\"correct\":true},"
                    + "{\"text\":\"are\",\"correct\":false}]}]}")
        .collect(
            Collectors.joining(
                ",",
                "{\"title\":\"Bài kiểm tra\",\"description\":\"60 câu\",\"durationMinutes\":60,"
                    + "\"cefrBands\":[20,40,60,75,90],\"shuffleOptions\":false,\"groups\":[",
                "]}"));
  }

  @Test
  void submittingSixtyAnsweredQuestionsUsesAtMostTenStatements() throws Exception {
    TestUser admin = user(Role.ADMIN);
    UUID testId = createTest(admin, "PLACEMENT");
    saveDraft(admin, testId, sixtyQuestionDraft(labelTopic()));
    publish(admin, testId);
    setPlacement(admin, testId);

    TestUser student = createProspect();
    UUID attemptId = start(student);
    List<String> qs = questions(attempt(student, attemptId), "SINGLE_CHOICE");
    assertThat(qs).hasSize(60);
    for (String q : qs) {
      choose(student, attemptId, q, correctOption(q)).andExpect(status().isNoContent());
    }
    vocab.size(); // nạp từ điển một lần cho cả ứng dụng, không thuộc chi phí nộp bài

    Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
    stats.clear();
    submit(student, attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.score").value(60.0))
        .andExpect(jsonPath("$.answers.length()").value(60));
    long statements = stats.getPrepareStatementCount();
    assertThat(statements).as("số câu SQL khi nộp 60 câu").isLessThanOrEqualTo(10);
  }
}
