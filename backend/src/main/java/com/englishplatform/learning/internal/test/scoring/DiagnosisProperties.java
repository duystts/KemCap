package com.englishplatform.learning.internal.test.scoring;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Ngưỡng chẩn đoán {@code app.placement.diagnosis.*} (FR-S17, FR-S31, R-20, R-21); chỉ đổi qua cấu
 * hình triển khai. Giá trị thiếu dùng mặc định của spec. Tỷ lệ phải trong (0, 1], số câu tối thiểu
 * ≥ 1; sai khoảng thì ứng dụng không khởi động (review B3b F8).
 *
 * @param levelPassRatio tỷ lệ điểm tối thiểu để đạt một mức CEFR (0,70)
 * @param weakTopicRatio tỷ lệ sai tối thiểu để chủ đề là "yếu" (0,50)
 * @param minQuestions số câu đã chấm tối thiểu của chủ đề yếu (2)
 * @param vocabKnownRatio tỷ lệ từ không đánh dấu tối thiểu để đạt một mức từ vựng (0,90)
 */
@Validated
@ConfigurationProperties("app.placement.diagnosis")
public record DiagnosisProperties(
    @DecimalMin(value = "0", inclusive = false) @DecimalMax("1") BigDecimal levelPassRatio,
    @DecimalMin(value = "0", inclusive = false) @DecimalMax("1") BigDecimal weakTopicRatio,
    @Min(1) Integer minQuestions,
    @DecimalMin(value = "0", inclusive = false) @DecimalMax("1") BigDecimal vocabKnownRatio) {

  public static final DiagnosisProperties DEFAULTS =
      new DiagnosisProperties(
          new BigDecimal("0.70"), new BigDecimal("0.50"), 2, new BigDecimal("0.90"));

  public DiagnosisProperties {
    levelPassRatio = levelPassRatio == null ? new BigDecimal("0.70") : levelPassRatio;
    weakTopicRatio = weakTopicRatio == null ? new BigDecimal("0.50") : weakTopicRatio;
    minQuestions = minQuestions == null ? 2 : minQuestions;
    vocabKnownRatio = vocabKnownRatio == null ? new BigDecimal("0.90") : vocabKnownRatio;
  }
}
