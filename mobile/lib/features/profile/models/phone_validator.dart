/// Số điện thoại Việt Nam (BUG-ADM-002), khớp `PhoneFormat.java` ở backend và `phone.ts` ở Web FE:
/// 10 chữ số bắt đầu bằng `0`, hoặc `+84` kèm 9 chữ số.
final RegExp phonePattern = RegExp(r'^(0|\+84)[0-9]{9}$');

const String phoneErrorMessage =
    'Số điện thoại gồm 10 chữ số bắt đầu bằng 0, hoặc +84 kèm 9 chữ số.';

/// Cho phép người dùng gõ kèm dấu cách, chấm, gạch để dễ đọc; gửi lên API dạng liền.
String normalizePhone(String value) {
  return value.replaceAll(RegExp(r'[\s.-]'), '');
}

/// Thông điệp lỗi tiếng Việt, hoặc `null` nếu hợp lệ (chấp nhận rỗng vì số điện thoại là tùy chọn).
String? phoneError(String value) {
  final normalized = normalizePhone(value);
  if (normalized.isEmpty || phonePattern.hasMatch(normalized)) {
    return null;
  }
  return phoneErrorMessage;
}
