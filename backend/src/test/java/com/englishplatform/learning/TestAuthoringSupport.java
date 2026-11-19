package com.englishplatform.learning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.support.ApiTestSupport;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** Dựng bài kiểm tra qua API thật cho IT của U3 (soạn bài, âm thanh, xem trước, test đầu vào). */
abstract class TestAuthoringSupport extends ApiTestSupport {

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

  /** Bài hợp lệ đủ 4 loại: một đáp án, nhiều đáp án, tự luận, nhóm nghe (+ nhóm đọc). */
  static String validDraft(UUID audioAssetId) {
    return """
        {"description":"Hướng dẫn","durationMinutes":30,"cefrBands":[20,40,60,75,90],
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
