import 'package:dio/dio.dart';

/// Lỗi validation theo từng trường từ RFC 9457 Problem Details.
class FieldError {
  const FieldError({required this.field, required this.message});

  final String field;
  final String message;

  factory FieldError.fromJson(Map<String, dynamic> json) {
    return FieldError(
      field: (json['field'] ?? '').toString(),
      message: (json['message'] ?? '').toString(),
    );
  }
}

/// Thông điệp tiếng Việt theo `code` nghiệp vụ, đồng bộ với
/// `frontend/src/components/useApiErrorToast.ts`.
const Map<String, String> kErrorMessages = {
  'NETWORK_ERROR': 'Không thể kết nối máy chủ.',
  'VALIDATION_FAILED': 'Dữ liệu chưa hợp lệ, vui lòng kiểm tra lại.',
  'UNAUTHENTICATED': 'Bạn chưa đăng nhập hoặc thông tin đăng nhập không đúng.',
  'TOKEN_EXPIRED': 'Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.',
  'FORBIDDEN': 'Bạn không có quyền thực hiện thao tác này.',
  'CONSENT_REQUIRED': 'Bạn cần đồng ý điều khoản và chính sách dữ liệu hiện hành.',
  'ROOM_NOT_OPEN':
      'Phòng học chỉ mở từ 10 phút trước giờ học đến 15 phút sau giờ kết thúc.',
  'NOT_FOUND': 'Không tìm thấy dữ liệu.',
  'SLOT_TAKEN': 'Khung giờ này vừa có người đặt, vui lòng chọn giờ khác.',
  'NO_SESSIONS_LEFT':
      'Gói học đã hết buổi. Vui lòng liên hệ giáo vụ để gia hạn.',
  'ENROLLMENT_NOT_ACTIVE':
      'Gói học chưa kích hoạt (chờ thanh toán), đã hết hạn hoặc đã hủy.',
  'CANCEL_WINDOW_PASSED':
      'Đã quá hạn chót nên không đổi lịch được. Bạn vẫn có thể hủy muộn.',
  'INVALID_STATE_TRANSITION': 'Thao tác không hợp lệ với trạng thái hiện tại.',
  'EMAIL_TAKEN': 'Email này đã được sử dụng.',
  'GUARDIAN_CONSENT_REQUIRED':
      'Học viên dưới 16 tuổi cần đồng ý của cha mẹ/người giám hộ.',
  'TEACHER_HAS_STUDENTS':
      'Giáo viên còn học viên được phân công — hãy đổi giáo viên trước.',
  'ANONYMIZED': 'Hồ sơ đã được ẩn danh hóa.',
  'EXCEPTION_OVERLAPS_SESSIONS':
      'Ngày nghỉ trùng buổi học đã đặt — hãy hủy các buổi đó trước.',
  'FEEDBACK_EXISTS': 'Bạn đã đánh giá buổi học này.',
  'FEEDBACK_WINDOW_CLOSED': 'Đã quá 7 ngày nên không đánh giá được nữa.',
  'MEETING_URL_MISSING':
      'Giáo viên chưa cài link phòng học. Hãy báo giáo viên hoặc giáo vụ.',
  'CONCURRENT_MODIFICATION':
      'Dữ liệu vừa được người khác thay đổi, vui lòng tải lại.',
  'INTERNAL_ERROR': 'Lỗi hệ thống, vui lòng thử lại sau.',
  // 002 — tự đăng ký, test thử trình độ, bài kiểm tra
  'RATE_LIMITED': 'Bạn thao tác quá nhiều lần. Vui lòng thử lại sau ít phút.',
  'EMAIL_NOT_VERIFIED':
      'Email chưa được xác thực. Hãy mở link trong email chúng tôi đã gửi.',
  'ACCOUNT_DEACTIVATED':
      'Tài khoản của bạn đã bị ngừng kích hoạt. Vui lòng liên hệ giáo vụ để được hỗ trợ.',
  'GUARDIAN_CONSENT_PENDING':
      'Tài khoản đang chờ trung tâm ghi nhận đồng ý của cha mẹ hoặc người giám hộ.',
  'TOKEN_INVALID':
      'Link không hợp lệ, đã hết hạn hoặc đã được dùng. Hãy yêu cầu gửi lại link mới.',
  'SELF_ENROLLMENT_PENDING_EXISTS':
      'Bạn đã có một gói đang chờ thanh toán. Hãy thanh toán hoặc hủy gói đó trước.',
  'PACKAGE_NOT_OPEN': 'Gói học này hiện không mở cho tự đăng ký.',
  'ENROLLMENT_NOT_CANCELLABLE':
      'Gói đã có thanh toán hoặc không phải gói bạn tự đăng ký; vui lòng liên hệ giáo vụ để hủy.',
  'ENROLLMENT_TEACHER_REQUIRED':
      'Cần phân công giáo viên trước khi ghi nhận thanh toán.',
  'CONSULTATION_OPEN_EXISTS':
      'Bạn đã có một yêu cầu tư vấn đang được xử lý.',
  'TEST_INVALID':
      'Bài kiểm tra còn lỗi nên chưa xuất bản được. Hãy xem danh sách lỗi.',
  'TEST_NOT_EDITABLE': 'Bài kiểm tra không sửa được ở trạng thái hiện tại.',
  'FILE_TYPE_NOT_ALLOWED':
      'Định dạng tệp không được hỗ trợ. Chỉ nhận mp3, m4a, wav hoặc webm.',
  'FILE_TOO_LARGE': 'Tệp vượt quá dung lượng cho phép (20 MB).',
  'PLACEMENT_UNAVAILABLE': 'Hiện chưa có bài test thử trình độ.',
  'RETAKE_NOT_YET': 'Bạn chưa thể làm lại bài test lúc này.',
  'ATTEMPT_CLOSED': 'Lượt làm bài đã nộp hoặc đã hết giờ.',
  'POINTS_OUT_OF_RANGE': 'Điểm nằm ngoài khoảng cho phép của câu hỏi.',
  'PLAY_LIMIT_REACHED': 'Bạn đã nghe hết số lần cho phép.',
  'REVEAL_NOT_ALLOWED':
      'Chỉ bài mục đích Dạy học mới được cho xem đáp án.',
  // Bổ sung 2026-11-25
  'TOPIC_NAME_TAKEN':
      'Đã có chủ đề cùng tên (không phân biệt chữ hoa, chữ thường).',
  'TEACHER_MISMATCH':
      'Học viên đã có giáo viên phụ trách. Mọi gói học dùng chung một giáo viên; muốn đổi, hãy đổi giáo viên ở trang học viên.',
  // 003 — bản nháp lộ trình
  'PATH_DRAFT_EXISTS':
      'Học viên đang có bản nháp lộ trình. Hãy xác nhận nếu muốn thay bản nháp đó.',
  'NO_PLACEMENT_RESULT':
      'Học viên chưa có kết quả test đầu vào đã chấm xong.',
  'PATH_DRAFT_EMPTY': 'Bản nháp chưa có chặng nào nên chưa duyệt được.',
};

const Set<String> _standardProblemFields = {
  'type',
  'title',
  'status',
  'detail',
  'instance',
  'code',
  'errors',
};

/// Lỗi API đã chuẩn hóa từ RFC 9457 Problem Details (port từ `client.ts`).
class ApiError implements Exception {
  const ApiError({
    required this.status,
    required this.code,
    required this.message,
    this.errors = const [],
    this.details = const {},
    this.isNetworkError = false,
  });

  final int status;
  final String code;
  final String message;
  final List<FieldError> errors;

  /// Trường bổ sung ngoài chuẩn RFC 9457 (vd. `sessions`, `retryAfterSeconds`).
  final Map<String, dynamic> details;
  final bool isNetworkError;

  /// Số giây cần chờ khi gặp 429 `RATE_LIMITED`.
  int? get retryAfterSeconds {
    final value = details['retryAfterSeconds'];
    if (value is int) return value;
    if (value is num) return value.toInt();
    if (value is String) return int.tryParse(value);
    return null;
  }

  /// Chuyển đổi [DioException] sang [ApiError].
  factory ApiError.fromDioException(DioException err) {
    if (err.error is ApiError) {
      return err.error as ApiError;
    }

    final response = err.response;
    if (response == null) {
      if (err.type == DioExceptionType.cancel) {
        return const ApiError(
          status: 0,
          code: 'REQUEST_CANCELLED',
          message: 'Yêu cầu đã bị hủy.',
          isNetworkError: true,
        );
      }
      return const ApiError(
        status: 0,
        code: 'NETWORK_ERROR',
        message: 'Không thể kết nối máy chủ.',
        isNetworkError: true,
      );
    }

    final status = response.statusCode ?? 0;
    final data = response.data;
    final body = data is Map<String, dynamic>
        ? data
        : data is Map
        ? Map<String, dynamic>.from(data)
        : null;

    final details = <String, dynamic>{};
    if (body != null) {
      for (final entry in body.entries) {
        if (!_standardProblemFields.contains(entry.key)) {
          details[entry.key] = entry.value;
        }
      }
    }

    // 429 RATE_LIMITED: số giây chờ lấy từ header Retry-After nếu body không có.
    final retryAfterRaw = response.headers.value('retry-after');
    final retryAfter = retryAfterRaw == null ? null : int.tryParse(retryAfterRaw.trim());
    if (details['retryAfterSeconds'] == null &&
        retryAfter != null &&
        retryAfter > 0) {
      details['retryAfterSeconds'] = retryAfter;
    }

    final fieldErrors = <FieldError>[];
    final rawErrors = body?['errors'];
    if (rawErrors is List) {
      for (final item in rawErrors) {
        if (item is Map<String, dynamic>) {
          fieldErrors.add(FieldError.fromJson(item));
        } else if (item is Map) {
          fieldErrors.add(FieldError.fromJson(Map<String, dynamic>.from(item)));
        }
      }
    }

    final rawCode = body?['code'];
    final code = rawCode is String && rawCode.isNotEmpty
        ? rawCode
        : (status >= 500 ? 'INTERNAL_ERROR' : 'UNKNOWN');

    final rawDetail = body?['detail'];
    final message = rawDetail is String && rawDetail.isNotEmpty
        ? rawDetail
        : (response.statusMessage ?? '');

    return ApiError(
      status: status,
      code: code,
      message: message,
      errors: fieldErrors,
      details: details,
    );
  }

  /// Thông điệp tiếng Việt ưu tiên hiển thị cho người dùng (khớp `errorMessage()` FE).
  String get displayMessage {
    if (errors.isNotEmpty) {
      final first = errors.first;
      final msg = first.message.isNotEmpty
          ? first.message
          : 'Dữ liệu không hợp lệ';
      return '$msg (${first.field})';
    }
    if (message.isNotEmpty &&
        message != 'Bad Request' &&
        message != 'Conflict' &&
        message != code) {
      return message;
    }
    return kErrorMessages[code] ??
        (message.isNotEmpty ? message : 'Đã có lỗi xảy ra.');
  }

  @override
  String toString() => displayMessage;
}

/// Lấy thông điệp tiếng Việt thân thiện từ mọi loại lỗi API / mạng.
String apiErrorMessage(Object error) {
  if (error is ApiError) return error.displayMessage;
  if (error is DioException) return ApiError.fromDioException(error).displayMessage;
  return 'Đã có lỗi xảy ra.';
}
