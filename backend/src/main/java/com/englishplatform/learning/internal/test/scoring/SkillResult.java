package com.englishplatform.learning.internal.test.scoring;

import com.englishplatform.learning.internal.test.authoring.Skill;
import java.math.BigDecimal;

/**
 * Kết quả một kỹ năng: {@code pending} khi còn tự luận chưa chấm (khi đó {@code cefr} null). Kỹ
 * năng không có câu nào thì không có dòng ("Chưa đánh giá").
 */
public record SkillResult(
    Skill skill, BigDecimal earned, BigDecimal max, boolean pending, CefrLevel cefr) {}
