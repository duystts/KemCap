package com.englishplatform.learning.internal.test.authoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Phiên bản bất biến sau xuất bản, sửa trên bản sao sâu (FR-S14, NFR-REL-06, R-13). */
class TestVersionTest {

  private static final Instant NOW = Instant.parse("2026-11-20T03:00:00Z");

  private com.englishplatform.learning.internal.test.authoring.Test test;
  private TestVersion draft;
  private final UUID audio = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    test =
        new com.englishplatform.learning.internal.test.authoring.Test(
            "Bài test", TestPurpose.PLACEMENT, TestScope.LIBRARY, UUID.randomUUID());
    draft = new TestVersion(test.getId(), 1);
    draft.setContent("Hướng dẫn", 30, new int[] {25, 45, 65, 80, 95}, true);
    TestGroup listening = draft.addGroup(GroupKind.LISTENING, "Nghe đoạn hội thoại", audio, 2);
    TestQuestion q =
        listening.addQuestion(
            QuestionType.SINGLE_CHOICE,
            "Họ gặp nhau ở đâu?",
            Skill.LISTENING,
            new BigDecimal("1.50"),
            "Giải thích",
            null,
            null);
    q.addOption("Ở trường", true);
    q.addOption("Ở nhà", false);
    test.attachDraft(draft);
  }

  private void assertNotEditable(Runnable action) {
    assertThatThrownBy(action::run)
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.code()).isEqualTo(ErrorCode.TEST_NOT_EDITABLE));
  }

  @Test
  void newTestIsDraftWithDraftVersion() {
    assertThat(test.getStatus()).isEqualTo(TestStatus.DRAFT);
    assertThat(test.getDraftVersionId()).isEqualTo(draft.getId());
    assertThat(test.getCurrentVersionId()).isNull();
    assertThat(draft.isDraft()).isTrue();
  }

  @Test
  void requireDraftPassesOnDraft() {
    draft.requireDraft();
  }

  @Test
  void publishFreezesVersionAndPointsTestAtIt() {
    test.publish(draft, null, NOW);

    assertThat(draft.getPublishedAt()).isEqualTo(NOW);
    assertThat(draft.getNumber()).isEqualTo(1);
    assertThat(draft.isDraft()).isFalse();
    assertThat(test.getCurrentVersionId()).isEqualTo(draft.getId());
    assertThat(test.getDraftVersionId()).isNull();
    assertThat(test.getStatus()).isEqualTo(TestStatus.PUBLISHED);
  }

  @Test
  void publishedVersionRejectsEveryChange() {
    test.publish(draft, null, NOW);
    TestGroup group = draft.getGroups().get(0);
    TestQuestion question = group.getQuestions().get(0);

    assertNotEditable(draft::requireDraft);
    assertNotEditable(() -> draft.setContent("Khác", 10, new int[] {20, 40, 60, 75, 90}, false));
    assertNotEditable(() -> draft.addGroup(GroupKind.SINGLE, null, null, null));
    assertNotEditable(draft::clearGroups);
    assertNotEditable(
        () ->
            group.addQuestion(
                QuestionType.ESSAY, "x", Skill.WRITING, BigDecimal.ONE, null, null, null));
    assertNotEditable(() -> question.addOption("Mới", false));
    assertNotEditable(() -> draft.publish(2, NOW));
  }

  @Test
  void secondPublishIncrementsNumber() {
    test.publish(draft, null, NOW);
    TestVersion next = draft.deepCopyAsDraft();
    test.attachDraft(next);

    test.publish(next, draft, NOW.plusSeconds(60));

    assertThat(next.getNumber()).isEqualTo(2);
    assertThat(test.getCurrentVersionId()).isEqualTo(next.getId());
    assertThat(test.getDraftVersionId()).isNull();
    assertThat(draft.getNumber()).isEqualTo(1);
    assertThat(draft.getPublishedAt()).isEqualTo(NOW);
  }

  @Test
  void deepCopyIsIndependentDraftSharingAudio() {
    test.publish(draft, null, NOW);

    TestVersion copy = draft.deepCopyAsDraft();

    assertThat(copy.getId()).isNotEqualTo(draft.getId());
    assertThat(copy.getTestId()).isEqualTo(test.getId());
    assertThat(copy.isDraft()).isTrue();
    assertThat(copy.getNumber()).isEqualTo(2);
    assertThat(copy.getDescription()).isEqualTo("Hướng dẫn");
    assertThat(copy.getDurationMinutes()).isEqualTo(30);
    assertThat(copy.getCefrBands()).containsExactly(25, 45, 65, 80, 95);
    assertThat(copy.isShuffleOptions()).isTrue();

    TestGroup g = copy.getGroups().get(0);
    TestGroup original = draft.getGroups().get(0);
    assertThat(g.getId()).isNotEqualTo(original.getId());
    assertThat(g.getAudioAssetId()).isEqualTo(audio);
    assertThat(g.getKind()).isEqualTo(GroupKind.LISTENING);
    assertThat(g.getPassage()).isEqualTo("Nghe đoạn hội thoại");
    assertThat(g.getMaxPlays()).isEqualTo(2);

    TestQuestion q = g.getQuestions().get(0);
    TestQuestion oq = original.getQuestions().get(0);
    assertThat(q.getId()).isNotEqualTo(oq.getId());
    assertThat(q.getPrompt()).isEqualTo(oq.getPrompt());
    assertThat(q.getPoints()).isEqualByComparingTo("1.50");
    assertThat(q.getExplanation()).isEqualTo("Giải thích");
    assertThat(q.getOptions())
        .extracting(TestOption::getText, TestOption::isCorrect)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("Ở trường", true),
            org.assertj.core.groups.Tuple.tuple("Ở nhà", false));
    assertThat(q.getOptions().get(0).getId()).isNotEqualTo(oq.getOptions().get(0).getId());

    // sửa bản sao không đổi bản gốc
    copy.clearGroups();
    assertThat(draft.getGroups()).hasSize(1);
  }

  @Test
  void copyToAnotherTestStartsAtVersionOne() {
    UUID otherTest = UUID.randomUUID();
    TestVersion copy = draft.copyTo(otherTest, 1);
    assertThat(copy.getTestId()).isEqualTo(otherTest);
    assertThat(copy.getNumber()).isEqualTo(1);
    assertThat(copy.getGroups().get(0).getAudioAssetId()).isEqualTo(audio);
  }

  @Test
  void unpublishOnlyFromPublished() {
    assertThatThrownBy(test::unpublish)
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
    test.publish(draft, null, NOW);
    test.unpublish();
    assertThat(test.getStatus()).isEqualTo(TestStatus.UNPUBLISHED);
  }
}
