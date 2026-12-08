package com.englishplatform.learning.internal.path.draft;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Tham số bộ sinh bản nháp lộ trình {@code app.learning.path-draft.*} (003 FR-P08, data-model.md,
 * NFR-CFG-01); chỉ đổi qua cấu hình triển khai. Giá trị thiếu dùng mặc định của spec; ngoài khoảng
 * thì ứng dụng không khởi động.
 *
 * @param maxWeakTopics số mục tối đa của chặng "Khắc phục chủ đề yếu" (10; 1–50)
 * @param maxWordsPerItem số từ tối đa liệt kê trong một mục từ vựng (30; 1–200)
 * @param knowledgeReinforceRatio loại kiến thức có tỷ lệ đúng dưới ngưỡng này → mục "Củng cố"
 *     (0,50; khoảng (0, 1])
 */
@Validated
@ConfigurationProperties("app.learning.path-draft")
public record PathDraftProperties(
    @Min(1) @Max(50) Integer maxWeakTopics,
    @Min(1) @Max(200) Integer maxWordsPerItem,
    @DecimalMin(value = "0", inclusive = false) @DecimalMax("1")
        BigDecimal knowledgeReinforceRatio) {

  public static final PathDraftProperties DEFAULTS =
      new PathDraftProperties(10, 30, new BigDecimal("0.50"));

  public PathDraftProperties {
    maxWeakTopics = maxWeakTopics == null ? 10 : maxWeakTopics;
    maxWordsPerItem = maxWordsPerItem == null ? 30 : maxWordsPerItem;
    knowledgeReinforceRatio =
        knowledgeReinforceRatio == null ? new BigDecimal("0.50") : knowledgeReinforceRatio;
  }
}
