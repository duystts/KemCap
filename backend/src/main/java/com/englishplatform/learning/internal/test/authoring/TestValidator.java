package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.learning.internal.test.scoring.CefrBands;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Lỗi chặn xuất bản (FR-S12 kể cả M-9); {@code path} trỏ tới đúng trường của bản nháp (vd. {@code
 * groups[0].questions[1].options[2].text}) để trình soạn U4 nhảy tới chỗ sai. Dùng cho {@code PUT
 * draft} (trả {@code issues} để trình soạn hiện ngay) và cho xuất bản (422 {@code TEST_INVALID}).
 */
public final class TestValidator {

  public static final int MIN_OPTIONS = 2;

  private TestValidator() {}

  public static List<ValidationIssue> validate(TestVersion version, TestPurpose purpose) {
    return validate(version, purpose, Set.of());
  }

  /**
   * Như {@link #validate(TestVersion, TestPurpose)} và báo {@code TOPIC_INACTIVE} cho câu gắn chủ
   * đề thuộc {@code inactiveTopicIds} (mọi mục đích). Bài PLACEMENT/BOTH bắt buộc đủ nhãn chẩn đoán
   * (FR-S29): mức, loại kiến thức, ít nhất một chủ đề.
   */
  public static List<ValidationIssue> validate(
      TestVersion version, TestPurpose purpose, Set<UUID> inactiveTopicIds) {
    Rules rules = new Rules(purpose.includesPlacement(), inactiveTopicIds);
    List<ValidationIssue> issues = new ArrayList<>();
    if (version.allQuestions().isEmpty()) {
      issues.add(issue("groups", "TEST_EMPTY", "Bài chưa có câu hỏi nào"));
    }
    if (purpose.includesPlacement()
        && (version.getDurationMinutes() == null || version.getDurationMinutes() <= 0)) {
      issues.add(
          issue(
              "durationMinutes",
              "PLACEMENT_DURATION_MISSING",
              "Bài test đầu vào cần có thời gian làm bài"));
    }
    if (!CefrBands.isValid(version.getCefrBands())) {
      issues.add(
          issue(
              "cefrBands",
              "CEFR_BANDS_NOT_ASCENDING",
              "Bảng ngưỡng CEFR phải tăng dần và nằm trong 0–100"));
    }
    List<TestGroup> groups = version.getGroups();
    for (int i = 0; i < groups.size(); i++) {
      validateGroup(groups.get(i), "groups[" + i + "]", rules, issues);
    }
    return issues;
  }

  private record Rules(boolean labelsRequired, Set<UUID> inactiveTopicIds) {}

  private static void validateGroup(
      TestGroup group, String path, Rules rules, List<ValidationIssue> issues) {
    List<TestQuestion> questions = group.getQuestions();
    switch (group.getKind()) {
      case LISTENING -> {
        if (group.getAudioAssetId() == null) {
          issues.add(
              issue(
                  path + ".audioAssetId",
                  "LISTENING_AUDIO_MISSING",
                  "Nhóm nghe chưa có tệp âm thanh"));
        }
        if (questions.isEmpty()) {
          issues.add(issue(path + ".questions", "GROUP_NO_QUESTIONS", "Nhóm nghe chưa có câu hỏi"));
        }
      }
      case READING -> {
        if (isBlank(group.getPassage())) {
          issues.add(
              issue(path + ".passage", "READING_PASSAGE_MISSING", "Nhóm đọc chưa có đoạn văn"));
        }
        if (questions.isEmpty()) {
          issues.add(issue(path + ".questions", "GROUP_NO_QUESTIONS", "Nhóm đọc chưa có câu hỏi"));
        }
      }
      case SINGLE -> {
        // nhóm một câu trống không gây lỗi riêng; bài trống đã báo TEST_EMPTY
      }
    }
    for (int j = 0; j < questions.size(); j++) {
      String qp = path + ".questions[" + j + "]";
      validateQuestion(questions.get(j), qp, issues);
      validateLabels(questions.get(j), qp, rules, issues);
    }
  }

  private static void validateLabels(
      TestQuestion q, String path, Rules rules, List<ValidationIssue> issues) {
    if (rules.labelsRequired()) {
      if (q.getLevel() == null) {
        issues.add(issue(path + ".level", "QUESTION_LEVEL_MISSING", "Câu hỏi chưa gán mức CEFR"));
      }
      if (q.getKnowledge() == null) {
        issues.add(
            issue(
                path + ".knowledge",
                "QUESTION_KNOWLEDGE_MISSING",
                "Câu hỏi chưa chọn loại kiến thức"));
      }
      if (q.getTopicIds().isEmpty()) {
        issues.add(
            issue(path + ".topicIds", "QUESTION_TOPIC_MISSING", "Câu hỏi chưa gắn chủ đề nào"));
      }
    }
    if (q.getTopicIds().stream().anyMatch(rules.inactiveTopicIds()::contains)) {
      issues.add(
          issue(
              path + ".topicIds",
              "TOPIC_INACTIVE",
              "Câu hỏi gắn chủ đề đã ngừng dùng, hãy chọn chủ đề khác"));
    }
  }

  private static void validateQuestion(TestQuestion q, String path, List<ValidationIssue> issues) {
    if (isBlank(q.getPrompt())) {
      issues.add(issue(path + ".prompt", "QUESTION_PROMPT_MISSING", "Câu hỏi chưa có nội dung"));
    }
    if (q.getSkill() == null) {
      issues.add(issue(path + ".skill", "QUESTION_SKILL_MISSING", "Câu hỏi chưa gắn kỹ năng"));
    }
    if (q.getPoints() == null || q.getPoints().signum() <= 0) {
      issues.add(
          issue(path + ".points", "QUESTION_POINTS_INVALID", "Điểm của câu phải là số dương"));
    }
    if (!q.getType().isChoice()) {
      return;
    }
    List<TestOption> options = q.getOptions();
    if (options.size() < MIN_OPTIONS || options.size() > q.getType().maxOptions()) {
      issues.add(
          issue(
              path + ".options",
              "CHOICE_OPTION_COUNT",
              "Câu cần từ " + MIN_OPTIONS + " đến " + q.getType().maxOptions() + " lựa chọn"));
    }
    long correct = options.stream().filter(TestOption::isCorrect).count();
    if (correct == 0) {
      issues.add(issue(path + ".options", "CHOICE_NO_CORRECT", "Câu chưa đánh dấu đáp án đúng"));
    } else if (correct > 1 && q.getType() == QuestionType.SINGLE_CHOICE) {
      issues.add(
          issue(
              path + ".options",
              "SINGLE_MULTIPLE_CORRECT",
              "Câu một đáp án chỉ được có một đáp án đúng"));
    }
    Set<String> seen = new HashSet<>();
    for (int k = 0; k < options.size(); k++) {
      String optionPath = path + ".options[" + k + "].text";
      String text = options.get(k).getText();
      if (isBlank(text)) {
        issues.add(issue(optionPath, "CHOICE_OPTION_EMPTY", "Lựa chọn đang để trống"));
      } else if (!seen.add(text.strip().toLowerCase(Locale.ROOT))) {
        issues.add(issue(optionPath, "CHOICE_OPTION_DUPLICATE", "Lựa chọn bị trùng"));
      }
    }
  }

  private static boolean isBlank(String s) {
    return s == null || s.isBlank();
  }

  private static ValidationIssue issue(String path, String code, String message) {
    return new ValidationIssue(path, code, message);
  }
}
