package com.englishplatform.shared.web;

import org.springframework.http.HttpStatus;

/** Mã lỗi nghiệp vụ — bảng cuối contracts/rest-api.md. Thông điệp mặc định tiếng Việt. */
public enum ErrorCode {
  VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ"),
  UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Chưa đăng nhập hoặc thông tin đăng nhập không đúng"),
  TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã hết hạn"),
  FORBIDDEN(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này"),
  CONSENT_REQUIRED(
      HttpStatus.FORBIDDEN, "Bạn cần đồng ý điều khoản và chính sách dữ liệu hiện hành"),
  ROOM_NOT_OPEN(HttpStatus.FORBIDDEN, "Phòng học chưa mở hoặc đã đóng"),
  NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy dữ liệu"),
  SLOT_TAKEN(HttpStatus.CONFLICT, "Khung giờ này vừa có người đặt"),
  NO_SESSIONS_LEFT(HttpStatus.CONFLICT, "Gói học đã hết buổi"),
  ENROLLMENT_NOT_ACTIVE(HttpStatus.CONFLICT, "Gói học chưa kích hoạt, đã hết hạn hoặc đã hủy"),
  CANCEL_WINDOW_PASSED(HttpStatus.CONFLICT, "Đã quá hạn chót đổi lịch"),
  INVALID_STATE_TRANSITION(HttpStatus.CONFLICT, "Thao tác không hợp lệ với trạng thái hiện tại"),
  EMAIL_TAKEN(HttpStatus.CONFLICT, "Email đã được sử dụng"),
  GUARDIAN_CONSENT_REQUIRED(
      HttpStatus.CONFLICT, "Học viên dưới 16 tuổi cần đồng ý của cha mẹ/người giám hộ"),
  TEACHER_HAS_STUDENTS(HttpStatus.CONFLICT, "Giáo viên còn học viên được phân công"),
  ANONYMIZED(HttpStatus.CONFLICT, "Hồ sơ đã được ẩn danh hóa"),
  EXCEPTION_OVERLAPS_SESSIONS(HttpStatus.CONFLICT, "Ngày nghỉ trùng buổi học đã đặt"),
  FEEDBACK_EXISTS(HttpStatus.CONFLICT, "Bạn đã đánh giá buổi học này"),
  FEEDBACK_WINDOW_CLOSED(HttpStatus.CONFLICT, "Đã quá hạn đánh giá buổi học"),
  MEETING_URL_MISSING(HttpStatus.CONFLICT, "Giáo viên chưa cài link phòng học"),
  CONCURRENT_MODIFICATION(
      HttpStatus.CONFLICT, "Dữ liệu vừa được người khác thay đổi, vui lòng tải lại"),

  // 002 — tự đăng ký, test thử trình độ, soạn bài kiểm tra (contracts/rest-api.md, Mã lỗi mới)
  RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Bạn thao tác quá nhiều lần, vui lòng thử lại sau"),
  EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN, "Email chưa được xác thực"),
  GUARDIAN_CONSENT_PENDING(
      HttpStatus.FORBIDDEN, "Tài khoản đang chờ đồng ý của cha mẹ/người giám hộ"),
  ACCOUNT_DEACTIVATED(
      HttpStatus.FORBIDDEN,
      "Tài khoản của bạn đã bị ngừng kích hoạt. Vui lòng liên hệ giáo vụ để được hỗ trợ."),
  TOKEN_INVALID(HttpStatus.GONE, "Liên kết không hợp lệ, đã hết hạn hoặc đã được sử dụng"),
  SELF_ENROLLMENT_PENDING_EXISTS(HttpStatus.CONFLICT, "Bạn đã có một gói đang chờ thanh toán"),
  PACKAGE_NOT_OPEN(HttpStatus.UNPROCESSABLE_CONTENT, "Gói học không mở cho tự đăng ký"),
  ENROLLMENT_NOT_CANCELLABLE(
      HttpStatus.CONFLICT,
      "Gói đã có thanh toán hoặc không phải gói bạn tự đăng ký; vui lòng liên hệ giáo vụ để hủy"),
  ENROLLMENT_TEACHER_REQUIRED(
      HttpStatus.CONFLICT, "Cần phân công giáo viên trước khi ghi nhận thanh toán"),
  CONSULTATION_OPEN_EXISTS(HttpStatus.CONFLICT, "Bạn đã có một yêu cầu tư vấn đang xử lý"),
  TEST_INVALID(HttpStatus.UNPROCESSABLE_CONTENT, "Bài kiểm tra còn lỗi, chưa thể xuất bản"),
  TEST_NOT_EDITABLE(HttpStatus.CONFLICT, "Bài kiểm tra không thể sửa ở trạng thái hiện tại"),
  FILE_TYPE_NOT_ALLOWED(
      HttpStatus.UNPROCESSABLE_CONTENT, "Định dạng tệp không được hỗ trợ (mp3, m4a, wav, webm)"),
  FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "Tệp vượt quá dung lượng cho phép (20 MB)"),
  PLACEMENT_UNAVAILABLE(HttpStatus.NOT_FOUND, "Hiện chưa có bài test thử trình độ"),
  RETAKE_NOT_YET(HttpStatus.CONFLICT, "Bạn chưa thể làm lại bài test lúc này"),
  ATTEMPT_CLOSED(HttpStatus.CONFLICT, "Lượt làm bài đã nộp hoặc đã hết giờ"),
  POINTS_OUT_OF_RANGE(HttpStatus.UNPROCESSABLE_CONTENT, "Điểm nằm ngoài khoảng cho phép"),
  PLAY_LIMIT_REACHED(HttpStatus.CONFLICT, "Đã hết số lần nghe cho phép"),
  REVEAL_NOT_ALLOWED(
      HttpStatus.UNPROCESSABLE_CONTENT, "Chỉ bài mục đích Dạy học mới được cho xem đáp án"),
  TOPIC_NAME_TAKEN(HttpStatus.CONFLICT, "Đã có chủ đề cùng tên"),
  TEACHER_MISMATCH(
      HttpStatus.CONFLICT, "Học viên đã có giáo viên phụ trách khác cho các gói đang học"),

  // 003 — bản nháp lộ trình sinh theo luật (contracts/rest-api.md, Mã lỗi mới)
  PATH_DRAFT_EXISTS(
      HttpStatus.CONFLICT, "Học viên đang có bản nháp lộ trình; xác nhận để thay bản nháp"),
  NO_PLACEMENT_RESULT(
      HttpStatus.UNPROCESSABLE_CONTENT, "Học viên chưa có kết quả test đầu vào đã chấm xong"),
  PATH_DRAFT_EMPTY(HttpStatus.UNPROCESSABLE_CONTENT, "Bản nháp chưa có chặng nào, chưa thể duyệt");

  private final HttpStatus status;
  private final String defaultMessage;

  ErrorCode(HttpStatus status, String defaultMessage) {
    this.status = status;
    this.defaultMessage = defaultMessage;
  }

  public HttpStatus status() {
    return status;
  }

  public String defaultMessage() {
    return defaultMessage;
  }
}
