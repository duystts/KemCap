/// Validator cho điểm chấm bài theo rule BUG-TCH-001:
/// Điểm bắt buộc (không null), hữu hạn, là bội của 0.5 trong khoảng 0.0 .. 10.0.
class AssignmentValidator {
  /// Kiểm tra điểm hợp lệ.
  ///
  /// Ném [ArgumentError] nếu:
  /// - [score] là `null`
  /// - [score] là `NaN` hoặc `Infinity` (`!score.isFinite`)
  /// - [score] < 0.0 hoặc > 10.0
  /// - [score] không phải bội chính xác của 0.5 (ví dụ: 8.3, 8.7, 8.00004)
  static void validateScore(double? score) {
    if (score == null) {
      throw ArgumentError('Điểm không được để trống');
    }

    if (!score.isFinite) {
      throw ArgumentError('Điểm phải là số hợp lệ, nhận được: $score');
    }

    if (score < 0.0 || score > 10.0) {
      throw ArgumentError(
        'Điểm phải trong khoảng 0.0 - 10.0, nhận được: $score',
      );
    }

    // Mọi bội của 0.5 trong 0..10 biểu diễn chính xác trong IEEE-754 double.
    final doubled = score * 2;
    if (doubled != doubled.truncateToDouble()) {
      throw ArgumentError(
        'Điểm phải là bội của 0.5 (ví dụ: 8.5, 9.0), nhận được: $score',
      );
    }
  }

  /// Kiểm tra điểm có hợp lệ không (không throw exception).
  static bool isValidScore(double? score) {
    try {
      validateScore(score);
      return true;
    } on ArgumentError {
      return false;
    }
  }
}
