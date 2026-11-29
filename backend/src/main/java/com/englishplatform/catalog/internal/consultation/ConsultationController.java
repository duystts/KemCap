package com.englishplatform.catalog.internal.consultation;

import com.englishplatform.catalog.internal.consultation.ConsultationService.Row;
import com.englishplatform.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Yêu cầu tư vấn (002 FR-S21): học viên gửi và xem yêu cầu của mình; giáo vụ xem danh sách và cập
 * nhật trạng thái.
 */
@RestController
class ConsultationController {

  private final ConsultationService service;

  ConsultationController(ConsultationService service) {
    this.service = service;
  }

  record CreateRequest(
      @NotBlank
          @Size(max = 20)
          @Pattern(regexp = "^[0-9+(). -]{8,20}$", message = "Số điện thoại không hợp lệ")
          String phone,
      @Size(max = 200) String preferredTime,
      @Size(max = 1000) String note) {}

  record UpdateRequest(@NotNull ConsultationStatus status, @Size(max = 1000) String handlerNote) {}

  /** Yêu cầu của chính học viên: không có ghi chú xử lý nội bộ của giáo vụ. */
  record MyRequestDto(
      UUID id,
      UUID studentId,
      String phone,
      String preferredTime,
      String note,
      ConsultationStatus status,
      Instant createdAt,
      Instant handledAt) {
    static MyRequestDto of(ConsultationRequest r) {
      return new MyRequestDto(
          r.getId(),
          r.getStudentId(),
          r.getPhone(),
          r.getPreferredTime(),
          r.getNote(),
          r.getStatus(),
          r.getCreatedAt(),
          r.getHandledAt());
    }
  }

  /**
   * {@code studentAnonymized}: người gửi đã ẩn danh — ghi chú xử lý mới không được lưu (FR-031), FE
   * ẩn ô ghi chú (review U7 F7).
   */
  record AdminRequestDto(
      UUID id,
      UUID studentId,
      String studentName,
      String studentEmail,
      boolean studentAnonymized,
      String phone,
      String preferredTime,
      String note,
      ConsultationStatus status,
      UUID handledBy,
      Instant handledAt,
      String handlerNote,
      Instant createdAt) {
    static AdminRequestDto of(Row row) {
      ConsultationRequest r = row.request();
      return new AdminRequestDto(
          r.getId(),
          r.getStudentId(),
          row.student() == null ? null : row.student().fullName(),
          row.student() == null ? null : row.student().email(),
          row.student() != null && row.student().anonymized(),
          r.getPhone(),
          r.getPreferredTime(),
          r.getNote(),
          r.getStatus(),
          r.getHandledBy(),
          r.getHandledAt(),
          r.getHandlerNote(),
          r.getCreatedAt());
    }
  }

  @PostMapping("/api/v1/consultation-requests")
  @PreAuthorize("hasRole('STUDENT')")
  @ResponseStatus(HttpStatus.CREATED)
  MyRequestDto create(@Valid @RequestBody CreateRequest r) {
    return MyRequestDto.of(
        service.create(CurrentUser.require().id(), r.phone(), r.preferredTime(), r.note()));
  }

  @GetMapping("/api/v1/me/consultation-requests")
  @PreAuthorize("hasRole('STUDENT')")
  List<MyRequestDto> mine() {
    return service.mine(CurrentUser.require().id()).stream().map(MyRequestDto::of).toList();
  }

  @GetMapping("/api/v1/consultation-requests")
  @PreAuthorize("hasRole('ADMIN')")
  List<AdminRequestDto> list(
      @RequestParam(required = false) ConsultationStatus status,
      @RequestParam(required = false) UUID studentId) {
    return service.list(status, studentId).stream().map(AdminRequestDto::of).toList();
  }

  @PatchMapping("/api/v1/consultation-requests/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  AdminRequestDto update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest r) {
    return AdminRequestDto.of(
        service.update(id, r.status(), r.handlerNote(), CurrentUser.require().id()));
  }
}
