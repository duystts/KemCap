package com.englishplatform.catalog.internal.web;

import com.englishplatform.catalog.internal.enrollment.EnrollmentService;
import com.englishplatform.catalog.internal.profile.TeacherProfile;
import com.englishplatform.catalog.internal.profile.TeacherProfileRepository;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserView;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /api/v1/me/teacher} (BUG-STU-005): học viên xem tóm tắt giáo viên phụ trách hiện tại
 * (FR-S32, 0..1) trên trang đặt lịch. Chưa có giáo viên → 404. Chỉ trả thông tin công khai của hồ
 * sơ giáo viên, không có email, số điện thoại hay link phòng học.
 */
@RestController
class MyTeacherController {

  private final EnrollmentService enrollments;
  private final TeacherProfileRepository teacherProfiles;
  private final UserDirectory userDirectory;

  MyTeacherController(
      EnrollmentService enrollments,
      TeacherProfileRepository teacherProfiles,
      UserDirectory userDirectory) {
    this.enrollments = enrollments;
    this.teacherProfiles = teacherProfiles;
    this.userDirectory = userDirectory;
  }

  record MyTeacherDto(UUID teacherId, String fullName, String bio, List<String> specialties) {}

  @GetMapping("/api/v1/me/teacher")
  @PreAuthorize("hasRole('STUDENT')")
  @Transactional(readOnly = true)
  MyTeacherDto myTeacher() {
    UUID teacherId = enrollments.currentTeacherOf(CurrentUser.require().id());
    if (teacherId == null) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "Bạn chưa có giáo viên phụ trách");
    }
    UserView teacher =
        userDirectory.find(teacherId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    Optional<TeacherProfile> profile = teacherProfiles.findById(teacherId);
    return new MyTeacherDto(
        teacherId,
        teacher.fullName(),
        profile.map(TeacherProfile::getBio).orElse(null),
        profile.map(TeacherProfile::getSpecialties).orElse(List.of()));
  }
}
