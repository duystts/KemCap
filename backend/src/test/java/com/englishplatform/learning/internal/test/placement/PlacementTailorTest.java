package com.englishplatform.learning.internal.test.placement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.englishplatform.learning.internal.proficiency.LearningGoal;
import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.authoring.TestQuestion;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import com.englishplatform.learning.internal.test.delivery.SelfAssessedLevel;
import com.englishplatform.learning.internal.test.scoring.CefrLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlacementTailorTest {

  @Test
  void beginnerCommunicationSkipsEssayAndHigherCefrLevels() {
    List<TestQuestion> questions = new ArrayList<>();
    for (int i = 0; i < 4; i++)
      questions.add(q(CefrLevel.A1, QuestionType.SINGLE_CHOICE, Skill.READING));
    for (int i = 0; i < 3; i++)
      questions.add(q(CefrLevel.A2, QuestionType.SINGLE_CHOICE, Skill.LISTENING));
    for (int i = 0; i < 2; i++)
      questions.add(q(CefrLevel.B1, QuestionType.SINGLE_CHOICE, Skill.READING));
    for (int i = 0; i < 3; i++)
      questions.add(q(CefrLevel.B2, QuestionType.SINGLE_CHOICE, Skill.READING));
    questions.add(q(CefrLevel.C1, QuestionType.SINGLE_CHOICE, Skill.READING));
    TestQuestion essay = q(CefrLevel.A2, QuestionType.ESSAY, Skill.WRITING);
    questions.add(essay);

    TestVersion version = versionWith(questions, 30);

    PlacementTailor.Selection sel =
        PlacementTailor.select(
            version, LearningGoal.Type.COMMUNICATION, SelfAssessedLevel.BEGINNER);

    assertThat(sel.tailored()).isTrue();
    assertThat(sel.totalVersionQuestions()).isEqualTo(14);
    assertThat(sel.questionCount()).isEqualTo(9);
    assertThat(sel.selectedQuestionIds()).doesNotContain(essay.getId());
    assertThat(sel.durationMinutes()).isEqualTo(19);
  }

  @Test
  void ieltsKeepsWritingEvenWhenCefrLevelIsOutsideSelfLevelBand() {
    List<TestQuestion> questions = new ArrayList<>();
    for (int i = 0; i < 4; i++)
      questions.add(q(CefrLevel.A1, QuestionType.SINGLE_CHOICE, Skill.READING));
    for (int i = 0; i < 4; i++)
      questions.add(q(CefrLevel.A2, QuestionType.SINGLE_CHOICE, Skill.READING));
    for (int i = 0; i < 3; i++)
      questions.add(q(CefrLevel.C1, QuestionType.SINGLE_CHOICE, Skill.READING));
    TestQuestion essayC1 = q(CefrLevel.C1, QuestionType.ESSAY, Skill.WRITING);
    questions.add(essayC1);

    TestVersion version = versionWith(questions, 30);

    PlacementTailor.Selection sel =
        PlacementTailor.select(version, LearningGoal.Type.IELTS, SelfAssessedLevel.BEGINNER);

    assertThat(sel.tailored()).isTrue();
    assertThat(sel.selectedQuestionIds()).contains(essayC1.getId());
    assertThat(sel.questionCount()).isEqualTo(9);
  }

  @Test
  void fallsBackToFullPaperWhenTooFewQuestionsMatch() {
    List<TestQuestion> questions = new ArrayList<>();
    for (int i = 0; i < 6; i++)
      questions.add(q(CefrLevel.A1, QuestionType.SINGLE_CHOICE, Skill.READING));
    for (int i = 0; i < 2; i++)
      questions.add(q(CefrLevel.C1, QuestionType.SINGLE_CHOICE, Skill.READING));

    TestVersion version = versionWith(questions, 20);

    PlacementTailor.Selection sel =
        PlacementTailor.select(version, LearningGoal.Type.IELTS, SelfAssessedLevel.ADVANCED);

    assertThat(sel.tailored()).isFalse();
    assertThat(sel.selectedQuestionIds()).isNull();
    assertThat(sel.questionCount()).isEqualTo(8);
    assertThat(sel.durationMinutes()).isEqualTo(20);
  }

  private static TestVersion versionWith(List<TestQuestion> questions, int duration) {
    TestVersion v = mock(TestVersion.class);
    when(v.allQuestions()).thenReturn(questions);
    when(v.getDurationMinutes()).thenReturn(duration);
    return v;
  }

  private static TestQuestion q(CefrLevel level, QuestionType type, Skill skill) {
    TestQuestion q = mock(TestQuestion.class);
    when(q.getId()).thenReturn(UUID.randomUUID());
    when(q.getLevel()).thenReturn(level);
    when(q.getType()).thenReturn(type);
    when(q.getSkill()).thenReturn(skill);
    return q;
  }
}
