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

  static final RegExp _decimalPattern = RegExp(r'^-?\d+(\.\d+)?$');

  /// Chuyển chuỗi nhập (hỗ trợ cả `"8,5"` và `"8.5"`) sang điểm hợp lệ,
  /// trả về `null` nếu rỗng, có dấu âm (kể cả `"-0"`), sai khoảng `0..10`
  /// hoặc không phải bội của `0.5`.
  static double? tryParseScore(String? raw) {
    if (raw == null) return null;
    final normalized = raw.trim().replaceAll(',', '.');
    if (normalized.isEmpty ||
        normalized.startsWith('-') ||
        !_decimalPattern.hasMatch(normalized)) {
      return null;
    }
    final parsed = double.tryParse(normalized);
    if (parsed == null || !isValidScore(parsed)) return null;
    return parsed == 0 ? 0.0 : parsed;
  }

  /// Trả thông báo lỗi tiếng Việt cho `TextFormField`, hoặc `null` nếu hợp lệ.
  static String? validateScoreInput(String? raw) {
    final text = (raw ?? '').trim();
    if (text.isEmpty) {
      return 'Vui lòng nhập điểm từ 0 đến 10 (bước 0.5)';
    }
    final normalized = text.replaceAll(',', '.');
    if (!_decimalPattern.hasMatch(normalized)) {
      return 'Điểm phải là số hợp lệ từ 0 đến 10, bước 0.5';
    }
    if (normalized.startsWith('-')) {
      return 'Điểm phải trong khoảng 0.0 - 10.0';
    }
    final parsed = double.tryParse(normalized);
    if (parsed == null || !parsed.isFinite) {
      return 'Điểm phải là số hợp lệ từ 0 đến 10, bước 0.5';
    }
    if (parsed < 0.0 || parsed > 10.0) {
      return 'Điểm phải trong khoảng 0.0 - 10.0';
    }
    if (!isValidScore(parsed)) {
      return 'Điểm phải là bội của 0.5 (ví dụ: 8.0, 8.5)';
    }
    return null;
  }

  /// Định dạng điểm gọn (ví dụ `8.0` -> `'8'`, `8.5` -> `'8.5'`).
  static String formatScore(double score) {
    if (score == score.truncateToDouble()) {
      return score.toInt().toString();
    }
    return score.toStringAsFixed(1);
  }
}
