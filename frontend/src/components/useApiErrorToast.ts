import { useCallback } from 'react'
import { toast } from 'sonner'
import { ApiError } from '@/lib/api/client'

/** Thông điệp tiếng Việt theo `code` nghiệp vụ (bảng cuối contracts/rest-api.md). */
export const ERROR_MESSAGES: Record<string, string> = {
  VALIDATION_FAILED: 'Dữ liệu chưa hợp lệ, vui lòng kiểm tra lại.',
  UNAUTHENTICATED: 'Bạn chưa đăng nhập hoặc thông tin đăng nhập không đúng.',
  TOKEN_EXPIRED: 'Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.',
  FORBIDDEN: 'Bạn không có quyền thực hiện thao tác này.',
  CONSENT_REQUIRED: 'Bạn cần đồng ý điều khoản và chính sách dữ liệu hiện hành.',
  ROOM_NOT_OPEN: 'Phòng học chỉ mở từ 10 phút trước giờ học đến 15 phút sau giờ kết thúc.',
  NOT_FOUND: 'Không tìm thấy dữ liệu.',
  SLOT_TAKEN: 'Khung giờ này vừa có người đặt, vui lòng chọn giờ khác.',
  NO_SESSIONS_LEFT: 'Gói học đã hết buổi. Vui lòng liên hệ giáo vụ để gia hạn.',
  ENROLLMENT_NOT_ACTIVE: 'Gói học chưa kích hoạt (chờ thanh toán), đã hết hạn hoặc đã hủy.',
  CANCEL_WINDOW_PASSED: 'Đã quá hạn chót nên không đổi lịch được. Bạn vẫn có thể hủy muộn.',
  INVALID_STATE_TRANSITION: 'Thao tác không hợp lệ với trạng thái hiện tại.',
  EMAIL_TAKEN: 'Email này đã được sử dụng.',
  GUARDIAN_CONSENT_REQUIRED: 'Học viên dưới 16 tuổi cần đồng ý của cha mẹ/người giám hộ.',
  TEACHER_HAS_STUDENTS: 'Giáo viên còn học viên được phân công — hãy đổi giáo viên trước.',
  ANONYMIZED: 'Hồ sơ đã được ẩn danh hóa.',
  EXCEPTION_OVERLAPS_SESSIONS: 'Ngày nghỉ trùng buổi học đã đặt — hãy hủy các buổi đó trước.',
  FEEDBACK_EXISTS: 'Bạn đã đánh giá buổi học này.',
  FEEDBACK_WINDOW_CLOSED: 'Đã quá 7 ngày nên không đánh giá được nữa.',
  MEETING_URL_MISSING: 'Giáo viên chưa cài link phòng học. Hãy báo giáo viên hoặc giáo vụ.',
  CONCURRENT_MODIFICATION: 'Dữ liệu vừa được người khác thay đổi, vui lòng tải lại.',
  INTERNAL_ERROR: 'Lỗi hệ thống, vui lòng thử lại sau.',
  // 002 — tự đăng ký, test thử trình độ, bài kiểm tra
  RATE_LIMITED: 'Bạn thao tác quá nhiều lần. Vui lòng thử lại sau ít phút.',
  EMAIL_NOT_VERIFIED: 'Email chưa được xác thực. Hãy mở link trong email chúng tôi đã gửi.',
  ACCOUNT_DEACTIVATED:
    'Tài khoản của bạn đã bị ngừng kích hoạt. Vui lòng liên hệ giáo vụ để được hỗ trợ.',
  GUARDIAN_CONSENT_PENDING:
    'Tài khoản đang chờ trung tâm ghi nhận đồng ý của cha mẹ hoặc người giám hộ.',
  TOKEN_INVALID: 'Link không hợp lệ, đã hết hạn hoặc đã được dùng. Hãy yêu cầu gửi lại link mới.',
  SELF_ENROLLMENT_PENDING_EXISTS:
    'Bạn đã có một gói đang chờ thanh toán. Hãy thanh toán hoặc hủy gói đó trước.',
  PACKAGE_NOT_OPEN: 'Gói học này hiện không mở cho tự đăng ký.',
  ENROLLMENT_NOT_CANCELLABLE:
    'Gói đã có thanh toán hoặc không phải gói bạn tự đăng ký; vui lòng liên hệ giáo vụ để hủy.',
  ENROLLMENT_TEACHER_REQUIRED: 'Cần phân công giáo viên trước khi ghi nhận thanh toán.',
  CONSULTATION_OPEN_EXISTS: 'Bạn đã có một yêu cầu tư vấn đang được xử lý.',
  TEST_INVALID: 'Bài kiểm tra còn lỗi nên chưa xuất bản được. Hãy xem danh sách lỗi.',
  TEST_NOT_EDITABLE: 'Bài kiểm tra không sửa được ở trạng thái hiện tại.',
  FILE_TYPE_NOT_ALLOWED: 'Định dạng tệp không được hỗ trợ. Chỉ nhận mp3, m4a, wav hoặc webm.',
  FILE_TOO_LARGE: 'Tệp vượt quá dung lượng cho phép (20 MB).',
  PLACEMENT_UNAVAILABLE: 'Hiện chưa có bài test thử trình độ.',
  RETAKE_NOT_YET: 'Bạn chưa thể làm lại bài test lúc này.',
  ATTEMPT_CLOSED: 'Lượt làm bài đã nộp hoặc đã hết giờ.',
  POINTS_OUT_OF_RANGE: 'Điểm nằm ngoài khoảng cho phép của câu hỏi.',
  PLAY_LIMIT_REACHED: 'Bạn đã nghe hết số lần cho phép.',
  REVEAL_NOT_ALLOWED: 'Chỉ bài mục đích Dạy học mới được cho xem đáp án.',
  // Bổ sung 2026-11-25
  TOPIC_NAME_TAKEN: 'Đã có chủ đề cùng tên (không phân biệt chữ hoa, chữ thường).',
  TEACHER_MISMATCH:
    'Học viên đã có giáo viên phụ trách. Mọi gói học dùng chung một giáo viên; muốn đổi, hãy đổi giáo viên ở trang học viên.',
  // 003 — bản nháp lộ trình
  PATH_DRAFT_EXISTS: 'Học viên đang có bản nháp lộ trình. Hãy xác nhận nếu muốn thay bản nháp đó.',
  NO_PLACEMENT_RESULT: 'Học viên chưa có kết quả test đầu vào đã chấm xong.',
  PATH_DRAFT_EMPTY: 'Bản nháp chưa có chặng nào nên chưa duyệt được.',
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    // 1. Nếu có lỗi theo từng trường cụ thể (Validation fields)
    if (error.errors && error.errors.length > 0) {
      const first = error.errors[0]
      return `${first.message || 'Dữ liệu không hợp lệ'} (${first.field})`
    }
    // 2. Nếu server có thông điệp giải thích cụ thể
    if (
      error.message &&
      error.message !== 'Bad Request' &&
      error.message !== 'Conflict' &&
      error.message !== error.code
    ) {
      return error.message
    }
    return ERROR_MESSAGES[error.code] ?? error.message ?? 'Đã có lỗi xảy ra.'
  }
  if (error instanceof TypeError) return 'Không kết nối được máy chủ.'
  return 'Đã có lỗi xảy ra.'
}

export function useApiErrorToast() {
  return useCallback((error: unknown) => {
    toast.error(errorMessage(error))
  }, [])
}
