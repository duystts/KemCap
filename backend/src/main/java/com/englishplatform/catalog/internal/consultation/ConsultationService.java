package com.englishplatform.catalog.internal.consultation;

import com.englishplatform.catalog.CatalogEvents.ConsultationRequested;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserView;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yêu cầu tư vấn (002 FR-S21, S-US4.1, S-US4.2): học viên (tiềm năng hoặc đang học) gửi, tối đa một
 * yêu cầu đang mở; giáo vụ xem, lọc theo trạng thái và cập nhật kèm ghi chú, lưu người và thời điểm
 * xử lý. Kết quả test không ghép ở đây (tránh vòng catalog → learning): FE gọi {@code GET
 * /students/{id}/proficiency}.
 */
@Service
public class ConsultationService {

  static final Set<ConsultationStatus> OPEN =
      EnumSet.of(ConsultationStatus.NEW, ConsultationStatus.CONTACTED);

  /** Một yêu cầu kèm người gửi (null nếu không còn tài khoản) cho danh sách của giáo vụ. */
  public record Row(ConsultationRequest request, UserView student) {}

  private final ConsultationRequestRepository requests;
  private final UserDirectory userDirectory;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  ConsultationService(
      ConsultationRequestRepository requests,
      UserDirectory userDirectory,
      ApplicationEventPublisher events,
      Clock clock) {
    this.requests = requests;
    this.userDirectory = userDirectory;
    this.events = events;
    this.clock = clock;
  }

  /** Đang có yêu cầu mở → 409 {@code CONSULTATION_OPEN_EXISTS} (cả khi hai request chen nhau). */
  @Transactional
  public ConsultationRequest create(
      UUID studentId, String phone, String preferredTime, String note) {
    userDirectory.requireNotAnonymized(studentId);
    if (phone == null || phone.isBlank()) {
      throw BusinessException.validation("phone", "Cần nhập số điện thoại");
    }
    if (requests.existsByStudentIdAndStatusIn(studentId, OPEN)) {
      throw new BusinessException(ErrorCode.CONSULTATION_OPEN_EXISTS);
    }
    ConsultationRequest request;
    try {
      request =
          requests.saveAndFlush(new ConsultationRequest(studentId, phone, preferredTime, note));
    } catch (DataIntegrityViolationException e) {
      // request song song: unique consultation_open_uq chặn bản sau
      throw new BusinessException(ErrorCode.CONSULTATION_OPEN_EXISTS);
    }
    events.publishEvent(new ConsultationRequested(request.getId(), studentId));
    return request;
  }

  @Transactional(readOnly = true)
  public List<ConsultationRequest> mine(UUID studentId) {
    return requests.findByStudentIdOrderByCreatedAtDesc(studentId);
  }

  /**
   * {@code studentId}: chỉ yêu cầu của một học viên (hồ sơ học viên phía giáo vụ, review U7 F3).
   */
  @Transactional(readOnly = true)
  public List<Row> list(ConsultationStatus status, UUID studentId) {
    List<ConsultationRequest> found = requests.search(status, studentId);
    Map<UUID, UserView> students =
        userDirectory
            .findAll(found.stream().map(ConsultationRequest::getStudentId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(UserView::id, Function.identity()));
    return found.stream().map(r -> new Row(r, students.get(r.getStudentId()))).toList();
  }

  /**
   * Khóa dòng trước khi kiểm chuyển trạng thái (review U7 F5): hai giáo vụ thao tác cùng lúc thì
   * người sau thấy trạng thái mới — "Đã liên hệ" sau "Đóng" nhận 409, không mở lại yêu cầu. Vi phạm
   * ràng buộc DB còn sót → 409 {@code CONCURRENT_MODIFICATION} thay vì 500.
   */
  @Transactional
  public Row update(UUID id, ConsultationStatus status, String handlerNote, UUID by) {
    ConsultationRequest request =
        requests.lockById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    // học viên đã ẩn danh: vẫn đóng được, nhưng không lưu văn bản tự do mới (FR-031)
    String note = userDirectory.isAnonymized(request.getStudentId()) ? null : handlerNote;
    request.handle(status, note, by, clock.instant());
    try {
      requests.flush();
    } catch (DataIntegrityViolationException e) {
      throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION);
    }
    return new Row(request, userDirectory.find(request.getStudentId()).orElse(null));
  }
}
