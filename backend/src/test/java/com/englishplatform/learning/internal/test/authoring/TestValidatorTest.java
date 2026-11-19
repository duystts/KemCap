package com.englishplatform.learning.internal.test.authoring;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Lỗi chặn xuất bản (FR-S12 kể cả M-9): mỗi lỗi sinh đúng một {@link ValidationIssue} có {@code
 * path} trỏ tới chỗ sai; bài hợp lệ → danh sách rỗng.
 */
class TestValidatorTest {

  private static final int[] DEFAULT_BANDS = {20, 40, 60, 75, 90};

  private TestVersion version;

  @BeforeEach
  void validBase() {
    version = new TestVersion(UUID.randomUUID(), 1);
    version.setContent("Hướng dẫn", 30, DEFAULT_BANDS, false);
  }

  private TestGroup singleGroup() {
    return version.addGroup(GroupKind.SINGLE, null, null, null);
  }

  private TestQuestion singleChoice(TestGroup group, String... texts) {
    TestQuestion q =
        group.addQuestion(
            QuestionType.SINGLE_CHOICE,
            "Câu hỏi",
            Skill.GRAMMAR_VOCAB,
            BigDecimal.ONE,
            null,
            null,
            null);
    for (int i = 0; i < texts.length; i++) {
      q.addOption(texts[i], i == 0);
    }
    return q;
  }

  private TestQuestion multiChoice(TestGroup group, int options) {
    TestQuestion q =
        group.addQuestion(
            QuestionType.MULTI_CHOICE,
            "Chọn các đáp án",
            Skill.READING,
            BigDecimal.TWO,
            null,
            null,
            null);
    for (int i = 0; i < options; i++) {
      q.addOption("Lựa chọn " + i, i < 2);
    }
    return q;
  }

  private List<ValidationIssue> validate(TestPurpose purpose) {
    return TestValidator.validate(version, purpose);
  }

  private List<ValidationIssue> validate() {
    return validate(TestPurpose.TEACHING);
  }

  private static void assertSingle(List<ValidationIssue> issues, String code, String path) {
    assertThat(issues).hasSize(1);
    assertThat(issues.get(0).code()).isEqualTo(code);
    assertThat(issues.get(0).path()).isEqualTo(path);
    assertThat(issues.get(0).message()).isNotBlank();
  }

  @Test
  void validTestHasNoIssues() {
    singleChoice(singleGroup(), "A", "B", "C");
    multiChoice(singleGroup(), 4);
    singleGroup()
        .addQuestion(
            QuestionType.ESSAY,
            "Viết đoạn văn",
            Skill.WRITING,
            BigDecimal.TEN,
            null,
            "Rubric",
            150);
    TestGroup listening = version.addGroup(GroupKind.LISTENING, null, UUID.randomUUID(), 2);
    singleChoice(listening, "Yes", "No");
    TestGroup reading = version.addGroup(GroupKind.READING, "Đoạn văn", null, null);
    singleChoice(reading, "True", "False");

    assertThat(validate(TestPurpose.PLACEMENT)).isEmpty();
  }

  @Test
  void emptyTest() {
    assertSingle(validate(), "TEST_EMPTY", "groups");
  }

  @Test
  void emptySingleGroupsStillCountAsEmptyTest() {
    singleGroup();
    assertSingle(validate(), "TEST_EMPTY", "groups");
  }

  @Test
  void promptMissing() {
    singleGroup()
        .addQuestion(QuestionType.ESSAY, "  ", Skill.WRITING, BigDecimal.ONE, null, null, null);
    assertSingle(validate(), "QUESTION_PROMPT_MISSING", "groups[0].questions[0].prompt");
  }

  @Test
  void skillMissing() {
    singleGroup().addQuestion(QuestionType.ESSAY, "Viết", null, BigDecimal.ONE, null, null, null);
    assertSingle(validate(), "QUESTION_SKILL_MISSING", "groups[0].questions[0].skill");
  }

  @Test
  void pointsMissing() {
    singleGroup().addQuestion(QuestionType.ESSAY, "Viết", Skill.WRITING, null, null, null, null);
    assertSingle(validate(), "QUESTION_POINTS_INVALID", "groups[0].questions[0].points");
  }

  @Test
  void pointsZero() {
    singleGroup()
        .addQuestion(QuestionType.ESSAY, "Viết", Skill.WRITING, BigDecimal.ZERO, null, null, null);
    assertSingle(validate(), "QUESTION_POINTS_INVALID", "groups[0].questions[0].points");
  }

  @Test
  void choiceWithoutCorrect() {
    TestQuestion q =
        singleGroup()
            .addQuestion(
                QuestionType.MULTI_CHOICE, "Chọn", Skill.READING, BigDecimal.ONE, null, null, null);
    q.addOption("A", false);
    q.addOption("B", false);
    assertSingle(validate(), "CHOICE_NO_CORRECT", "groups[0].questions[0].options");
  }

  @Test
  void optionEmpty() {
    singleChoice(singleGroup(), "A", "B", " ");
    assertSingle(validate(), "CHOICE_OPTION_EMPTY", "groups[0].questions[0].options[2].text");
  }

  @Test
  void optionDuplicateIgnoresCaseAndSpaces() {
    singleChoice(singleGroup(), "Apple", "Banana", " apple ");
    assertSingle(validate(), "CHOICE_OPTION_DUPLICATE", "groups[0].questions[0].options[2].text");
  }

  @Test
  void singleWithOneOption() {
    singleChoice(singleGroup(), "Chỉ một");
    assertSingle(validate(), "CHOICE_OPTION_COUNT", "groups[0].questions[0].options");
  }

  @Test
  void singleWithSevenOptions() {
    singleChoice(singleGroup(), "1", "2", "3", "4", "5", "6", "7");
    assertSingle(validate(), "CHOICE_OPTION_COUNT", "groups[0].questions[0].options");
  }

  @Test
  void singleWithSixOptionsIsFine() {
    singleChoice(singleGroup(), "1", "2", "3", "4", "5", "6");
    assertThat(validate()).isEmpty();
  }

  @Test
  void multiWithEightOptionsIsFine() {
    multiChoice(singleGroup(), 8);
    assertThat(validate()).isEmpty();
  }

  @Test
  void multiWithNineOptions() {
    multiChoice(singleGroup(), 9);
    assertSingle(validate(), "CHOICE_OPTION_COUNT", "groups[0].questions[0].options");
  }

  @Test
  void singleWithTwoCorrect() {
    TestQuestion q = singleChoice(singleGroup(), "A", "B", "C");
    q.addOption("D", true);
    assertSingle(validate(), "SINGLE_MULTIPLE_CORRECT", "groups[0].questions[0].options");
  }

  @Test
  void listeningWithoutAudio() {
    singleChoice(version.addGroup(GroupKind.LISTENING, null, null, null), "Yes", "No");
    assertSingle(validate(), "LISTENING_AUDIO_MISSING", "groups[0].audioAssetId");
  }

  @Test
  void listeningWithoutQuestions() {
    singleChoice(singleGroup(), "A", "B");
    version.addGroup(GroupKind.LISTENING, null, UUID.randomUUID(), null);
    assertSingle(validate(), "GROUP_NO_QUESTIONS", "groups[1].questions");
  }

  @Test
  void readingWithoutQuestions() {
    singleChoice(singleGroup(), "A", "B");
    version.addGroup(GroupKind.READING, "Đoạn văn", null, null);
    assertSingle(validate(), "GROUP_NO_QUESTIONS", "groups[1].questions");
  }

  @Test
  void readingWithoutPassage() {
    singleChoice(version.addGroup(GroupKind.READING, "", null, null), "True", "False");
    assertSingle(validate(), "READING_PASSAGE_MISSING", "groups[0].passage");
  }

  @ParameterizedTest
  @EnumSource(
      value = TestPurpose.class,
      names = {"PLACEMENT", "BOTH"})
  void placementWithoutDuration(TestPurpose purpose) {
    version.setContent(null, null, DEFAULT_BANDS, false);
    singleChoice(singleGroup(), "A", "B");
    assertSingle(validate(purpose), "PLACEMENT_DURATION_MISSING", "durationMinutes");
  }

  @Test
  void teachingWithoutDurationIsFine() {
    version.setContent(null, null, DEFAULT_BANDS, false);
    singleChoice(singleGroup(), "A", "B");
    assertThat(validate(TestPurpose.TEACHING)).isEmpty();
  }

  @Test
  void cefrBandsNotAscending() {
    version.setContent(null, 30, new int[] {20, 40, 30, 75, 90}, false);
    singleChoice(singleGroup(), "A", "B");
    assertSingle(validate(), "CEFR_BANDS_NOT_ASCENDING", "cefrBands");
  }

  @Test
  void pathUsesPositionInArrays() {
    singleChoice(singleGroup(), "A", "B");
    TestGroup second = singleGroup();
    second.addQuestion(QuestionType.ESSAY, "Viết", Skill.WRITING, BigDecimal.ONE, null, null, null);
    TestQuestion q = singleChoice(version.addGroup(GroupKind.READING, "Văn", null, null), "A", "B");
    singleChoice(version.getGroups().get(2), "X", "Y", "");
    assertThat(q).isNotNull();
    assertSingle(validate(), "CHOICE_OPTION_EMPTY", "groups[2].questions[1].options[2].text");
  }

  @Test
  void severalIssuesAreAllListed() {
    TestQuestion q =
        singleGroup().addQuestion(QuestionType.SINGLE_CHOICE, "", null, null, null, null, null);
    q.addOption("A", false);
    q.addOption("A", false);
    assertThat(validate())
        .extracting(ValidationIssue::code)
        .containsExactlyInAnyOrder(
            "QUESTION_PROMPT_MISSING",
            "QUESTION_SKILL_MISSING",
            "QUESTION_POINTS_INVALID",
            "CHOICE_NO_CORRECT",
            "CHOICE_OPTION_DUPLICATE");
  }
}
