package com.englishplatform.learning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.support.ApiTestSupport;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** Dựng bài kiểm tra qua API thật cho IT của U3 (soạn bài, âm thanh, xem trước, test đầu vào). */
abstract class TestAuthoringSupport extends ApiTestSupport {

  /** Chủ đề dùng chung để bài mẫu đủ nhãn chẩn đoán (FR-S29); tạo một lần, không bị ngừng dùng. */
  static final UUID LABEL_TOPIC = UUID.fromString("00000000-0000-0000-0000-00000000a9a9");

  @Autowired JdbcTemplate supportJdbc;

  /** Đảm bảo {@link #LABEL_TOPIC} có trong {@code test_topic} và đang dùng. */
  UUID labelTopic() {
    supportJdbc.update(
        """
        insert into test_topic (id, name, active, created_at, updated_at)
        values (?, 'Chủ đề dùng chung của IT', true, now(), now())
        on conflict do nothing
        """,
        LABEL_TOPIC);
    return LABEL_TOPIC;
  }

  /** mp3 giả có thẻ ID3, đủ dài để thử Range. */
  static byte[] mp3Bytes(int size) {
    byte[] head = "ID3\u0004\u0000".getBytes(StandardCharsets.US_ASCII);
    byte[] content = Arrays.copyOf(head, size);
    for (int i = head.length; i < size; i++) {
      content[i] = (byte) (i % 251);
    }
    return content;
  }

  /** Multipart không đi qua {@code call()} (Spring 7 tách kiểu builder); gắn Bearer trực tiếp. */
  ResultActions upload(MockMultipartHttpServletRequestBuilder request, TestUser as)
      throws Exception {
    return mvc.perform(request.header("Authorization", as.bearer()));
  }

  UUID createTest(TestUser as, String purpose) throws Exception {
    return UUID.fromString(
        read(
            call(
                    post("/api/v1/tests"),
                    as,
                    "{\"title\":\"Bài " + UUID.randomUUID() + "\",\"purpose\":\"" + purpose + "\"}")
                .andExpect(status().isCreated()),
            "$.id"));
  }

  UUID uploadAudio(TestUser as) throws Exception {
    MockMultipartFile file =
        new MockMultipartFile("file", "bai-nghe.mp3", "audio/mpeg", mp3Bytes(4096));
    return UUID.fromString(
        read(
            upload(multipart("/api/v1/test-media").file(file), as).andExpect(status().isCreated()),
            "$.assetId"));
  }

  /**
   * Bài hợp lệ đủ 4 loại: một đáp án, nhiều đáp án, tự luận, nhóm nghe (+ nhóm đọc); mọi câu có đủ
   * nhãn chẩn đoán (FR-S29) nên xuất bản được với mọi mục đích.
   */
  String validDraft(UUID audioAssetId) {
    return withLabels(unlabelledDraft(audioAssetId), labelTopic());
  }

  /** Gắn mức A2, loại Ngữ pháp và một chủ đề cho mọi câu của bản nháp mẫu. */
  static String withLabels(String draft, UUID topicId) {
    return draft.replace(
        "{\"type\":",
        "{\"level\":\"A2\",\"knowledge\":\"GRAMMAR\",\"topicIds\":[\"" + topicId + "\"],\"type\":");
  }

  /** Như {@link #validDraft} nhưng chưa gán nhãn (chỉ xuất bản được bài Dạy học). */
  static String unlabelledDraft(UUID audioAssetId) {
    return """
        {"title":"Bài kiểm tra","description":"Hướng dẫn","durationMinutes":30,"cefrBands":[20,40,60,75,90],
         "shuffleOptions":false,"groups":[
          {"kind":"SINGLE","questions":[{"type":"SINGLE_CHOICE","prompt":"She ___ a teacher.",
            "skill":"GRAMMAR_VOCAB","points":1,"explanation":"Động từ to be","options":[
              {"text":"is","correct":true},{"text":"are","correct":false},{"text":"am","correct":false}]}]},
          {"kind":"SINGLE","questions":[{"type":"MULTI_CHOICE","prompt":"Chọn các danh từ",
            "skill":"GRAMMAR_VOCAB","points":2,"options":[
              {"text":"book","correct":true},{"text":"run","correct":false},{"text":"pen","correct":true}]}]},
          {"kind":"SINGLE","questions":[{"type":"ESSAY","prompt":"Viết về gia đình bạn",
            "skill":"WRITING","points":5,"rubric":"Ngữ pháp, từ vựng","wordLimit":120,"options":[]}]},
          {"kind":"LISTENING","audioAssetId":"%s","maxPlays":2,"questions":[
            {"type":"SINGLE_CHOICE","prompt":"Họ ở đâu?","skill":"LISTENING","points":1,
             "options":[{"text":"Trường","correct":true},{"text":"Nhà","correct":false}]}]},
          {"kind":"READING","passage":"Tom lives in Hanoi.","questions":[
            {"type":"SINGLE_CHOICE","prompt":"Tom sống ở đâu?","skill":"READING","points":1,
             "options":[{"text":"Hanoi","correct":true},{"text":"Hue","correct":false}]}]}
        ]}
        """
        .formatted(audioAssetId);
  }

  void saveDraft(TestUser as, UUID testId, String draft) throws Exception {
    call(put("/api/v1/tests/" + testId + "/draft"), as, draft).andExpect(status().isOk());
  }

  void publish(TestUser as, UUID testId) throws Exception {
    call(post("/api/v1/tests/" + testId + "/publish"), as).andExpect(status().isOk());
  }

  /** Bài đã xuất bản (phiên bản 1) của {@code as}. */
  UUID publishedTest(TestUser as, String purpose) throws Exception {
    UUID id = createTest(as, purpose);
    saveDraft(as, id, validDraft(uploadAudio(as)));
    publish(as, id);
    return id;
  }
}
