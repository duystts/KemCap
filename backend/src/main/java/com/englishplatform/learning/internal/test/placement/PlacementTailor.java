package com.englishplatform.learning.internal.test.placement;

import com.englishplatform.learning.internal.proficiency.LearningGoal;
import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.authoring.TestQuestion;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import com.englishplatform.learning.internal.test.delivery.SelfAssessedLevel;
import com.englishplatform.learning.internal.test.scoring.CefrLevel;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Lọc tập câu hỏi phù hợp của một phiên bản test đầu vào dựa trên Aim và mức tự đánh giá hiện tại.
 * Luôn giữ tối thiểu {@value #MIN_TAILORED_QUESTIONS} câu để chẩn đoán CEFR chính xác; nếu bộ lọc
 * không thu gọn hợp lệ thì trả toàn bộ đề.
 */
public final class PlacementTailor {

  public static final int MIN_TAILORED_QUESTIONS = 6;

  private PlacementTailor() {}

  public record Selection(
      List<UUID> selectedQuestionIds,
      int totalVersionQuestions,
      int questionCount,
      Integer durationMinutes,
      boolean tailored) {

    public static Selection full(TestVersion version) {
      int total = version.allQuestions().size();
      return new Selection(null, total, total, version.getDurationMinutes(), false);
    }
  }

  public static Selection select(
      TestVersion version, LearningGoal.Type goalType, SelfAssessedLevel selfLevel) {
    List<TestQuestion> all = version.allQuestions();
    int total = all.size();
    if (total <= MIN_TAILORED_QUESTIONS || (goalType == null && selfLevel == null)) {
      return Selection.full(version);
    }

    Set<CefrLevel> allowedLevels = allowedCefrLevels(selfLevel);
    boolean skipEssayForBeginnerComm =
        (goalType == LearningGoal.Type.COMMUNICATION || goalType == LearningGoal.Type.KIDS)
            && (selfLevel == SelfAssessedLevel.BEGINNER
                || selfLevel == SelfAssessedLevel.ELEMENTARY);
    boolean alwaysKeepWriting =
        goalType == LearningGoal.Type.IELTS || goalType == LearningGoal.Type.BUSINESS;

    List<UUID> picked =
        all.stream()
            .filter(
                q -> {
                  if (skipEssayForBeginnerComm && q.getType() == QuestionType.ESSAY) {
                    return false;
                  }
                  if (alwaysKeepWriting && q.getSkill() == Skill.WRITING) {
                    return true;
                  }
                  if (q.getLevel() == null) {
                    return true;
                  }
                  return allowedLevels.contains(q.getLevel());
                })
            .map(TestQuestion::getId)
            .toList();

    if (picked.size() < MIN_TAILORED_QUESTIONS || picked.size() >= total) {
      return Selection.full(version);
    }

    Integer baseDuration = version.getDurationMinutes();
    Integer adjustedDuration =
        baseDuration == null
            ? null
            : Math.max(10, (int) Math.round(baseDuration * (double) picked.size() / total));

    return new Selection(picked, total, picked.size(), adjustedDuration, true);
  }

  private static Set<CefrLevel> allowedCefrLevels(SelfAssessedLevel selfLevel) {
    if (selfLevel == null) {
      return EnumSet.allOf(CefrLevel.class);
    }
    return switch (selfLevel) {
      case BEGINNER -> EnumSet.of(CefrLevel.A1, CefrLevel.A2, CefrLevel.B1);
      case ELEMENTARY -> EnumSet.of(CefrLevel.A1, CefrLevel.A2, CefrLevel.B1, CefrLevel.B2);
      case INTERMEDIATE -> EnumSet.of(CefrLevel.A2, CefrLevel.B1, CefrLevel.B2, CefrLevel.C1);
      case UPPER_INTERMEDIATE -> EnumSet.of(CefrLevel.B1, CefrLevel.B2, CefrLevel.C1, CefrLevel.C2);
      case ADVANCED -> EnumSet.of(CefrLevel.B2, CefrLevel.C1, CefrLevel.C2);
    };
  }
}
