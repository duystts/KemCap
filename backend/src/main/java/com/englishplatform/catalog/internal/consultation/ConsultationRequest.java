package com.englishplatform.catalog.internal.consultation;

import com.englishplatform.shared.persistence.BaseEntity;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Yêu cầu tư vấn của học viên (002 FR-S21). Mỗi học viên tối đa một yêu cầu đang mở (unique một
 * phần {@code consultation_open_uq}). Ẩn danh hóa xóa số điện thoại, khung giờ, ghi chú và ghi chú
 * xử lý; giữ trạng thái và mốc thời gian (NFR-PRIV-02).
 */
@Entity
@Table(name = "consultation_request")
public class ConsultationRequest extends BaseEntity {

  private static final DateTimeFormatter NOTE_STAMP =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

  @Column(name = "student_id", nullable = false)
  private UUID studentId;

  private String phone;

  @Column(name = "preferred_time")
  private String preferredTime;

  private String note;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ConsultationStatus status = ConsultationStatus.NEW;

  @Column(name = "handled_by")
  private UUID handledBy;

  @Column(name = "handled_at")
  private Instant handledAt;

  @Column(name = "handler_note")
  private String handlerNote;

  protected ConsultationRequest() {}

  public ConsultationRequest(UUID studentId, String phone, String preferredTime, String note) {
    this.studentId = studentId;
    this.phone = phone.trim();
    this.preferredTime = blankToNull(preferredTime);
    this.note = blankToNull(note);
  }

  /**
   * {@code NEW→CONTACTED}, {@code NEW→CLOSED}, {@code CONTACTED→CLOSED}; khác → 409. Ghi chú xử lý
   * được nối thêm, mỗi dòng có mốc thời gian (giờ Việt Nam), không ghi đè ghi chú cũ (review U7
   * F7). Tối đa hai lần xử lý nên cột {@code TEXT} đủ chứa.
   */
  public void handle(ConsultationStatus next, String handlerNote, UUID by, Instant now) {
    if (next == null || !status.canMoveTo(next)) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    status = next;
    if (handlerNote != null && !handlerNote.isBlank()) {
      String entry = "[" + NOTE_STAMP.format(now) + "] " + handlerNote.trim();
      this.handlerNote = this.handlerNote == null ? entry : this.handlerNote + "\n" + entry;
    }
    handledBy = by;
    handledAt = now;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  public UUID getStudentId() {
    return studentId;
  }

  public String getPhone() {
    return phone;
  }

  public String getPreferredTime() {
    return preferredTime;
  }

  public String getNote() {
    return note;
  }

  public ConsultationStatus getStatus() {
    return status;
  }

  public UUID getHandledBy() {
    return handledBy;
  }

  public Instant getHandledAt() {
    return handledAt;
  }

  public String getHandlerNote() {
    return handlerNote;
  }
}
