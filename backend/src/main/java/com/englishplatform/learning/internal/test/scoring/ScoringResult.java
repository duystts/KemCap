package com.englishplatform.learning.internal.test.scoring;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Kết quả chấm. {@code perQuestionPoints}: mọi câu, giá trị null = tự luận chưa chấm. {@code
 * overallCefr} tính trên các câu đã chấm (M-20), null khi chưa chấm câu nào. {@code score10} null
 * khi còn câu chờ chấm hoặc bài không có điểm.
 */
public record ScoringResult(
    Map<UUID, BigDecimal> perQuestionPoints,
    List<SkillResult> skills,
    BigDecimal score,
    BigDecimal maxScore,
    CefrLevel overallCefr,
    BigDecimal score10,
    boolean pending) {}
