package com.englishplatform.learning.internal.test.placement;

import com.englishplatform.learning.internal.test.authoring.Test;
import com.englishplatform.learning.internal.test.authoring.TestRepository;
import com.englishplatform.learning.internal.test.authoring.TestScope;
import com.englishplatform.learning.internal.test.authoring.TestStatus;
import com.englishplatform.learning.internal.test.authoring.ValidationIssue;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cài đặt test đầu vào công khai (FR-S15, S-US2.14): tối đa một bài, phải đã xuất bản và có mục
 * đích Test đầu vào (hoặc Cả hai). Bài đang công khai không gỡ xuất bản được (M-8).
 */
@Service
public class PlacementSettingService {

  private final PlacementSettingRepository settings;
  private final TestRepository tests;

  PlacementSettingService(PlacementSettingRepository settings, TestRepository tests) {
    this.settings = settings;
    this.tests = tests;
  }

  public record View(UUID testId, String testTitle) {}

  @Transactional(readOnly = true)
  public View get() {
    UUID testId = settings.findSingleton().getTestId();
    return new View(
        testId, testId == null ? null : tests.findById(testId).map(Test::getTitle).orElse(null));
  }

  /** {@code testId == null} bỏ cài đặt. */
  @Transactional
  public View set(UUID testId, UUID adminId) {
    PlacementSetting setting = settings.findSingletonForUpdate();
    if (testId != null) {
      Test test =
          tests
              .findById(testId)
              .orElseThrow(() -> BusinessException.validation("testId", "Không tìm thấy bài"));
      if (test.getStatus() != TestStatus.PUBLISHED) {
        throw BusinessException.validation("testId", "Bài chưa xuất bản");
      }
      if (!test.getPurpose().includesPlacement()) {
        throw BusinessException.validation("testId", "Bài không có mục đích Test đầu vào");
      }
      // review U3 F1: test công khai phải là bài thư viện chung, không phải bài riêng giáo viên
      if (test.getScope() != TestScope.LIBRARY) {
        throw new BusinessException(ErrorCode.TEST_INVALID)
            .withDetail(
                "issues",
                List.of(
                    new ValidationIssue(
                        "scope",
                        "PLACEMENT_SCOPE_NOT_LIBRARY",
                        "Chỉ bài trong thư viện chung mới làm test đầu vào công khai được")));
      }
    }
    setting.change(testId, adminId);
    return get();
  }

  @Transactional(readOnly = true)
  public boolean isPublicPlacement(UUID testId) {
    return testId.equals(settings.findSingleton().getTestId());
  }

  /** Bài test đầu vào công khai hiện tại (U5 dùng). */
  @Transactional(readOnly = true)
  public Optional<UUID> currentTestId() {
    return Optional.ofNullable(settings.findSingleton().getTestId());
  }
}
