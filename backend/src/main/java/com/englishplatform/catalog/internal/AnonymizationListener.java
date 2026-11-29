package com.englishplatform.catalog.internal;

import com.englishplatform.catalog.EnrollmentSource;
import com.englishplatform.catalog.EnrollmentStatus;
import com.englishplatform.catalog.internal.consultation.ConsultationRequestRepository;
import com.englishplatform.catalog.internal.consultation.ConsultationStatus;
import com.englishplatform.catalog.internal.enrollment.EnrollmentRepository;
import com.englishplatform.catalog.internal.enrollment.TeacherAssignmentHistoryRepository;
import com.englishplatform.catalog.internal.profile.StudentProfileRepository;
import com.englishplatform.identity.StudentAnonymized;
import java.time.Clock;
import java.util.EnumSet;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Ẩn danh hóa (FR-031): xóa {@code notes}, {@code self_reported_level}, {@code occupation}, lý do
 * đổi giáo viên, lý do hủy ghi danh và (002 NFR-PRIV-02) số điện thoại, khung giờ, ghi chú, ghi chú
 * xử lý của yêu cầu tư vấn — trạng thái và mốc thời gian giữ nguyên. Idempotent — Event Publication
 * Registry có thể phát lại khi khởi động lại.
 *
 * <p>Review U7 F9: yêu cầu tư vấn đang mở được đóng ({@code CLOSED}, {@code handled_at}) để không
 * còn trong hàng đợi của giáo vụ; ghi danh tự đăng ký đang chờ thanh toán bị hủy (không lưu lý do)
 * để không còn tính vào công nợ.
 */
@Component
class AnonymizationListener {

  private final StudentProfileRepository profiles;
  private final TeacherAssignmentHistoryRepository assignmentHistory;
  private final EnrollmentRepository enrollments;
  private final ConsultationRequestRepository consultations;
  private final Clock clock;

  AnonymizationListener(
      StudentProfileRepository profiles,
      TeacherAssignmentHistoryRepository assignmentHistory,
      EnrollmentRepository enrollments,
      ConsultationRequestRepository consultations,
      Clock clock) {
    this.profiles = profiles;
    this.assignmentHistory = assignmentHistory;
    this.enrollments = enrollments;
    this.consultations = consultations;
    this.clock = clock;
  }

  @ApplicationModuleListener
  void on(StudentAnonymized event) {
    profiles.findById(event.studentId()).ifPresent(profile -> profile.anonymize());
    assignmentHistory.clearReasonsOf(event.studentId());
    enrollments.clearCancelReasonsOf(event.studentId());
    consultations.anonymizeOf(event.studentId());
    consultations.closeOpenOf(
        event.studentId(),
        EnumSet.of(ConsultationStatus.NEW, ConsultationStatus.CONTACTED),
        clock.instant());
    enrollments
        .findFirstByStudentIdAndSourceAndStatus(
            event.studentId(), EnrollmentSource.SELF, EnrollmentStatus.PENDING_PAYMENT)
        .ifPresent(e -> e.cancel(null, null, clock.instant()));
  }
}
