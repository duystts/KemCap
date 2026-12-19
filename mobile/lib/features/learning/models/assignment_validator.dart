/// Validator cho điểm chấm bài theo rule BUG-TCH-001:
/// Điểm phải là bội của 0.5 trong khoảng [0.0 .. 10.0]
class AssignmentValidator {
  /// Kiểm tra điểm hợp lệ
  /// 
  /// Throws [ArgumentError] nếu:
  /// - Điểm < 0.0 hoặc > 10.0
  /// - Điểm không phải bội của 0.5 (ví dụ: 8.3, 8.7)
  /// 
  /// Hợp lệ: 0.0, 0.5, 1.0, 1.5, ... 8.5, 9.0, 9.5, 10.0
  /// Không hợp lệ: 8.3, 8.7, 10.1, -0.5
  static void validateScore(double? score) {
    if (score == null) return;

    // Kiểm tra khoảng [0.0, 10.0]
    if (score < 0.0 || score > 10.0) {
      throw ArgumentError(
        'Điểm phải trong khoảng 0.0 - 10.0, nhận được: $score',
      );
    }

    // Kiểm tra bội của 0.5
    // Nhân 2 để tránh lỗi floating point: 8.5 * 2 = 17.0 (chia hết cho 1)
    final doubled = score * 2;
    final remainder = doubled % 1;

    // Cho phép sai số nhỏ do floating point (< 0.0001)
    if (remainder > 0.0001) {
      throw ArgumentError(
        'Điểm phải là bội của 0.5 (ví dụ: 8.5, 9.0), nhận được: $score',
      );
    }
  }

  /// Kiểm tra điểm có hợp lệ không (không throw exception)
  static bool isValidScore(double? score) {
    try {
      validateScore(score);
      return true;
    } catch (_) {
      return false;
    }
  }
}
