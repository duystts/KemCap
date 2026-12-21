/// Tiện ích ngày giờ theo múi giờ người dùng (mặc định `Asia/Ho_Chi_Minh`, UTC+7).
///
/// Server luôn lưu và trả UTC ISO-8601; tránh dùng `DateTime.now().toIso8601String().slice(0, 10)`
/// vì trước 07:00 sáng giờ VN sẽ bị lệch về ngày hôm trước.
class DateTimeUtils {
  DateTimeUtils._();

  static const String defaultTimeZone = 'Asia/Ho_Chi_Minh';

  static const Map<String, Duration> _namedOffsets = {
    'UTC': Duration.zero,
    'GMT': Duration.zero,
    'Z': Duration.zero,
    'ASIA/HO_CHI_MINH': Duration(hours: 7),
    'ASIA/SAIGON': Duration(hours: 7),
    'ASIA/BANGKOK': Duration(hours: 7),
    'ASIA/JAKARTA': Duration(hours: 7),
    'ASIA/SINGAPORE': Duration(hours: 8),
    'ASIA/KUALA_LUMPUR': Duration(hours: 8),
    'ASIA/SHANGHAI': Duration(hours: 8),
    'ASIA/TAIPEI': Duration(hours: 8),
    'ASIA/TOKYO': Duration(hours: 9),
    'ASIA/SEOUL': Duration(hours: 9),
  };

  static final RegExp _offsetPattern = RegExp(
    r'^(?:(?:GMT|UTC))?([+-])(\d{1,2})(?::?(\d{2}))?$',
    caseSensitive: false,
  );

  /// Suy ra độ lệch UTC của `timeZone` (mặc định UTC+7 cho VN).
  static Duration offsetForTimeZone([String? timeZone]) {
    if (timeZone == null || timeZone.trim().isEmpty) {
      return const Duration(hours: 7);
    }
    final normalized = timeZone.trim().toUpperCase();
    final named = _namedOffsets[normalized];
    if (named != null) return named;

    final match = _offsetPattern.firstMatch(normalized);
    if (match != null) {
      final sign = match.group(1) == '-' ? -1 : 1;
      final hours = int.parse(match.group(2)!);
      final minutes = match.group(3) == null ? 0 : int.parse(match.group(3)!);
      return Duration(minutes: sign * (hours * 60 + minutes));
    }
    return const Duration(hours: 7);
  }

  /// Chuyển một thời điểm [at] sang đồng hồ tường (wall-clock) trong `timeZone`,
  /// trả về `DateTime.utc(...)` mang các trường năm/tháng/ngày/giờ/phút địa phương.
  static DateTime toZonedWallClock(
    DateTime at, {
    String timeZone = defaultTimeZone,
  }) {
    return at.toUtc().add(offsetForTimeZone(timeZone));
  }

  /// Định dạng ngày lịch `"YYYY-MM-DD"` của [at] theo `timeZone`.
  static String zonedDateString(
    DateTime at, {
    String timeZone = defaultTimeZone,
  }) {
    final z = toZonedWallClock(at, timeZone: timeZone);
    return '${z.year.toString().padLeft(4, '0')}-'
        '${z.month.toString().padLeft(2, '0')}-'
        '${z.day.toString().padLeft(2, '0')}';
  }

  /// Ngày hôm nay `"YYYY-MM-DD"` theo `timeZone` (an toàn trước 07:00 sáng VN).
  static String todayDateString({
    DateTime? now,
    String timeZone = defaultTimeZone,
  }) {
    return zonedDateString(now ?? DateTime.now().toUtc(), timeZone: timeZone);
  }

  /// Cộng/trừ [days] ngày lịch vào chuỗi `"YYYY-MM-DD"`.
  static String addDays(String dateString, int days) {
    final parts = dateString.split('-');
    final y = int.parse(parts[0]);
    final m = int.parse(parts[1]);
    final d = int.parse(parts[2]);
    final shifted = DateTime.utc(y, m, d + days);
    return '${shifted.year.toString().padLeft(4, '0')}-'
        '${shifted.month.toString().padLeft(2, '0')}-'
        '${shifted.day.toString().padLeft(2, '0')}';
  }

  /// Thời điểm UTC của 00:00 ngày [dateString] trong `timeZone`.
  static DateTime startOfZonedDayUtc(
    String dateString, {
    String timeZone = defaultTimeZone,
  }) {
    final parts = dateString.split('-');
    final y = int.parse(parts[0]);
    final m = int.parse(parts[1]);
    final d = int.parse(parts[2]);
    return DateTime.utc(y, m, d).subtract(offsetForTimeZone(timeZone));
  }

  /// Khoảng `[00:00 ngày đó, 00:00 ngày kế)` theo `timeZone`, dạng ISO-8601 UTC.
  static ({String from, String to}) zonedDayRangeIso(
    String dateString, {
    String timeZone = defaultTimeZone,
  }) {
    return (
      from: startOfZonedDayUtc(dateString, timeZone: timeZone).toIso8601String(),
      to: startOfZonedDayUtc(
        addDays(dateString, 1),
        timeZone: timeZone,
      ).toIso8601String(),
    );
  }

  /// `dd/MM/yyyy HH:mm` theo `timeZone`.
  static String formatDateTime(
    DateTime at, {
    String timeZone = defaultTimeZone,
  }) {
    return '${formatDate(at, timeZone: timeZone)} ${formatTime(at, timeZone: timeZone)}';
  }

  /// `dd/MM/yyyy` theo `timeZone`.
  static String formatDate(
    DateTime at, {
    String timeZone = defaultTimeZone,
  }) {
    final z = toZonedWallClock(at, timeZone: timeZone);
    return '${z.day.toString().padLeft(2, '0')}/'
        '${z.month.toString().padLeft(2, '0')}/'
        '${z.year.toString().padLeft(4, '0')}';
  }

  /// `HH:mm` theo `timeZone`.
  static String formatTime(
    DateTime at, {
    String timeZone = defaultTimeZone,
  }) {
    final z = toZonedWallClock(at, timeZone: timeZone);
    return '${z.hour.toString().padLeft(2, '0')}:'
        '${z.minute.toString().padLeft(2, '0')}';
  }

  /// Phân tích ISO-8601 UTC và định dạng theo `timeZone` (`datetime` / `date` / `time`).
  static String formatIso(
    String? isoValue, {
    String timeZone = defaultTimeZone,
    String mode = 'datetime',
  }) {
    if (isoValue == null || isoValue.isEmpty) return '—';
    final parsed = DateTime.tryParse(isoValue);
    if (parsed == null) return isoValue;
    return switch (mode) {
      'date' => formatDate(parsed, timeZone: timeZone),
      'time' => formatTime(parsed, timeZone: timeZone),
      _ => formatDateTime(parsed, timeZone: timeZone),
    };
  }

  /// Nhãn độ lệch UTC ngắn gọn (vd: `"GMT+7"` cho `Asia/Ho_Chi_Minh`, `"GMT"` cho `UTC`).
  static String utcOffsetLabel([String timeZone = defaultTimeZone]) {
    final offset = offsetForTimeZone(timeZone);
    if (offset == Duration.zero) return 'GMT';
    final sign = offset.isNegative ? '-' : '+';
    final absMinutes = offset.inMinutes.abs();
    final hours = absMinutes ~/ 60;
    final minutes = absMinutes % 60;
    if (minutes == 0) return 'GMT$sign$hours';
    return 'GMT$sign$hours:${minutes.toString().padLeft(2, '0')}';
  }
}
