package com.englishplatform.learning.internal.test.placement;

import com.englishplatform.learning.internal.proficiency.LearningGoal;
import com.englishplatform.learning.internal.test.authoring.Test;
import com.englishplatform.learning.internal.test.authoring.TestRepository;
import com.englishplatform.learning.internal.test.authoring.TestScope;
import com.englishplatform.learning.internal.test.authoring.TestStatus;
import com.englishplatform.learning.internal.test.authoring.ValidationIssue;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cài đặt test đầu vào công khai (FR-S15, S-US2.14): bài mặc định và (tùy chọn) bài riêng cho từng
 * nhóm mục tiêu (Aim). Mọi bài được gán phải đã xuất bản, thuộc thư viện chung và có mục đích Test
 * đầu vào (hoặc Cả hai). Bài đang công khai không gỡ xuất bản được (M-8).
 */
@Service
public class PlacementSettingService {

  private final PlacementSettingRepository settings;
  private final PlacementAimSettingRepository aimSettings;
  private final TestRepository tests;
  private final Clock clock;

  PlacementSettingService(
      PlacementSettingRepository settings,
      PlacementAimSettingRepository aimSettings,
      TestRepository tests,
      Clock clock) {
    this.settings = settings;
    this.aimSettings = aimSettings;
    this.tests = tests;
    this.clock = clock;
  }

  public record AimTestView(LearningGoal.Type goalType, UUID testId, String testTitle) {}

  public record View(UUID testId, String testTitle, List<AimTestView> aimTests) {
    public View {
      aimTests = aimTests == null ? List.of() : List.copyOf(aimTests);
    }
  }

  @Transactional(readOnly = true)
  public View get() {
    UUID testId = settings.findSingleton().getTestId();
    List<PlacementAimSetting> mapped = aimSettings.findAllByOrderByGoalTypeAsc();
    Map<UUID, String> titles = new HashMap<>();
    List<UUID> ids = new java.util.ArrayList<>();
    if (testId != null) ids.add(testId);
    mapped.forEach(m -> ids.add(m.getTestId()));
    if (!ids.isEmpty()) {
      tests.findAllById(ids).forEach(t -> titles.put(t.getId(), t.getTitle()));
    }
    List<AimTestView> aimViews =
        mapped.stream()
            .map(m -> new AimTestView(m.getGoalType(), m.getTestId(), titles.get(m.getTestId())))
            .toList();
    return new View(testId, testId == null ? null : titles.get(testId), aimViews);
  }

  /** {@code testId == null} bỏ cài đặt bài mặc định. */
  @Transactional
  public View set(UUID testId, UUID adminId) {
    PlacementSetting setting = settings.findSingletonForUpdate();
    if (testId != null) {
      validatePublicPlacementCandidate(testId);
    }
    setting.change(testId, adminId);
    return get();
  }

  /** Gán bài test riêng cho một nhóm Aim; {@code testId == null} bỏ gán (dùng bài mặc định). */
  @Transactional
  public View setForAim(LearningGoal.Type goalType, UUID testId, UUID adminId) {
    if (goalType == null) {
      throw BusinessException.validation("goalType", "Thiếu nhóm mục tiêu");
    }
    if (testId == null) {
      aimSettings.deleteById(goalType);
      return get();
    }
    validatePublicPlacementCandidate(testId);
    PlacementAimSetting existing = aimSettings.findById(goalType).orElse(null);
    if (existing == null) {
      aimSettings.save(new PlacementAimSetting(goalType, testId, adminId, clock.instant()));
    } else {
      existing.change(testId, adminId, clock.instant());
    }
    return get();
  }

  @Transactional(readOnly = true)
  public boolean isPublicPlacement(UUID testId) {
    return testId.equals(settings.findSingleton().getTestId())
        || aimSettings.existsByTestId(testId);
  }

  /** Bài test đầu vào công khai mặc định hiện tại. */
  @Transactional(readOnly = true)
  public Optional<UUID> currentTestId() {
    return Optional.ofNullable(settings.findSingleton().getTestId());
  }

  /** Bài test đầu vào riêng cho nhóm mục tiêu (nếu Admin đã gán). */
  @Transactional(readOnly = true)
  public Optional<UUID> aimTestId(LearningGoal.Type goalType) {
    if (goalType == null) {
      return Optional.empty();
    }
    return aimSettings.findById(goalType).map(PlacementAimSetting::getTestId);
  }

  private void validatePublicPlacementCandidate(UUID testId) {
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
}
