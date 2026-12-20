package com.englishplatform.learning;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Tóm tắt kết quả test đầu vào gần nhất của học viên dùng để sinh lộ trình AI. */
public record PlacementSummary(
    UUID attemptId,
    String overallCefr,
    String vocabLevel,
    List<String> weakTopics,
    List<String> unknownWords,
    Map<String, String> skillCefrs,
    boolean preliminary,
    String aimGoalType,
    String aimTargetCefr,
    String aimTargetLabel,
    String aimSelfLevel,
    Integer aimWeeklyHours) {

  public PlacementSummary {
    weakTopics = weakTopics == null ? List.of() : List.copyOf(weakTopics);
    unknownWords = unknownWords == null ? List.of() : List.copyOf(unknownWords);
    skillCefrs = skillCefrs == null ? Map.of() : Map.copyOf(skillCefrs);
  }

  public PlacementSummary(
      UUID attemptId,
      String overallCefr,
      String vocabLevel,
      List<String> weakTopics,
      List<String> unknownWords,
      Map<String, String> skillCefrs) {
    this(
        attemptId,
        overallCefr,
        vocabLevel,
        weakTopics,
        unknownWords,
        skillCefrs,
        false,
        null,
        null,
        null,
        null,
        null);
  }
}
