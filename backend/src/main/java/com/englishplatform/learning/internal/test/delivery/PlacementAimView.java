package com.englishplatform.learning.internal.test.delivery;

/** Mục tiêu học tập (Aim) gắn với một lượt test đầu vào để hiện ở đề làm và trang kết quả. */
public record PlacementAimView(
    String goalType,
    String targetCefr,
    String targetLabel,
    String selfAssessedLevel,
    Integer weeklyHours,
    boolean tailored,
    int totalVersionQuestions,
    int selectedQuestions) {}
