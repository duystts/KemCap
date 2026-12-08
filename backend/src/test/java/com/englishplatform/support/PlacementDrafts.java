package com.englishplatform.support;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Bản nháp bài test đầu vào đủ nhãn chẩn đoán (FR-S29) cho IT của U5: câu ngữ pháp A1, câu từ vựng
 * nhiều đáp án A2, đọc hiểu A2; tùy chọn thêm tự luận B1 và nhóm nghe A1 ({@code maxPlays = 2}).
 */
public final class PlacementDrafts {

  /** Chủ đề dùng chung của IT (cùng id với {@code TestAuthoringSupport.LABEL_TOPIC}). */
  public static final UUID TOPIC = UUID.fromString("00000000-0000-0000-0000-00000000a9a9");

  private PlacementDrafts() {}

  public static UUID ensureTopic(JdbcTemplate jdbc) {
    jdbc.update(
        """
        insert into test_topic (id, name, active, created_at, updated_at)
        values (?, 'Chủ đề dùng chung của IT', true, now(), now())
        on conflict do nothing
        """,
        TOPIC);
    return TOPIC;
  }

  private static String labels(String level, String knowledge, UUID topic) {
    return "\"level\":\""
        + level
        + "\",\"knowledge\":\""
        + knowledge
        + "\",\"topicIds\":[\""
        + topic
        + "\"],";
  }

  /**
   * @param audioAssetId null = không có nhóm nghe
   * @param essay thêm câu tự luận (lượt nộp xong sẽ chờ chấm)
   */
  public static String draft(UUID topic, UUID audioAssetId, boolean essay, int durationMinutes) {
    List<String> groups = new ArrayList<>();
    groups.add(
        "{\"kind\":\"SINGLE\",\"questions\":[{"
            + labels("A1", "GRAMMAR", topic)
            + "\"type\":\"SINGLE_CHOICE\",\"prompt\":\"She ___ a teacher.\","
            + "\"skill\":\"GRAMMAR_VOCAB\",\"points\":1,\"explanation\":\"Động từ to be\","
            + "\"options\":[{\"text\":\"is\",\"correct\":true},{\"text\":\"are\",\"correct\":false}]}]}");
    groups.add(
        "{\"kind\":\"SINGLE\",\"questions\":[{"
            + labels("A2", "VOCAB", topic)
            + "\"type\":\"MULTI_CHOICE\",\"prompt\":\"Choose the nouns\","
            + "\"skill\":\"GRAMMAR_VOCAB\",\"points\":2,\"options\":[{\"text\":\"book\",\"correct\":true},"
            + "{\"text\":\"run\",\"correct\":false},{\"text\":\"pen\",\"correct\":true}]}]}");
    if (essay) {
      groups.add(
          "{\"kind\":\"SINGLE\",\"questions\":[{"
              + labels("B1", "COMPREHENSION", topic)
              + "\"type\":\"ESSAY\",\"prompt\":\"Write about your family\",\"skill\":\"WRITING\","
              + "\"points\":5,\"rubric\":\"Ngữ pháp, từ vựng\",\"wordLimit\":120,\"options\":[]}]}");
    }
    if (audioAssetId != null) {
      groups.add(
          "{\"kind\":\"LISTENING\",\"audioAssetId\":\""
              + audioAssetId
              + "\",\"maxPlays\":2,\"questions\":[{"
              + labels("A1", "COMPREHENSION", topic)
              + "\"type\":\"SINGLE_CHOICE\",\"prompt\":\"Where are they?\",\"skill\":\"LISTENING\","
              + "\"points\":1,\"options\":[{\"text\":\"school\",\"correct\":true},"
              + "{\"text\":\"home\",\"correct\":false}]}]}");
    }
    groups.add(
        "{\"kind\":\"READING\",\"passage\":\"Tom lives in Hanoi with his family.\",\"questions\":[{"
            + labels("A2", "COMPREHENSION", topic)
            + "\"type\":\"SINGLE_CHOICE\",\"prompt\":\"Where does Tom live?\",\"skill\":\"READING\","
            + "\"points\":1,\"options\":[{\"text\":\"Hanoi\",\"correct\":true},"
            + "{\"text\":\"Hue\",\"correct\":false}]}]}");
    return "{\"title\":\"Bài kiểm tra\",\"description\":\"Hướng dẫn\",\"durationMinutes\":"
        + durationMinutes
        + ",\"cefrBands\":[20,40,60,75,90],\"shuffleOptions\":false,\"groups\":["
        + String.join(",", groups)
        + "]}";
  }
}
