import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/utils/date_time_utils.dart';

void main() {
  test('không lệch ngày trước 07:00 sáng giờ Việt Nam', () {
    // 23:30 UTC ngày 20/12 = 06:30 sáng ngày 21/12 giờ VN (UTC+7)
    final utcInstant = DateTime.parse('2026-12-20T23:30:00Z');
    expect(DateTimeUtils.zonedDateString(utcInstant), '2026-12-21');
    expect(DateTimeUtils.formatDate(utcInstant), '21/12/2026');
    expect(DateTimeUtils.formatTime(utcInstant), '06:30');
    expect(DateTimeUtils.formatDateTime(utcInstant), '21/12/2026 06:30');
  });

  test('zonedDayRangeIso trả đúng khoảng [00:00, 00:00+1d) theo UTC+7', () {
    final range = DateTimeUtils.zonedDayRangeIso('2026-12-21');
    expect(range.from, '2026-12-20T17:00:00.000Z');
    expect(range.to, '2026-12-21T17:00:00.000Z');
  });

  test('addDays cộng/trừ ngày lịch an toàn qua cuối tháng/năm', () {
    expect(DateTimeUtils.addDays('2026-12-31', 1), '2027-01-01');
    expect(DateTimeUtils.addDays('2027-01-01', -1), '2026-12-31');
  });

  test('utcOffsetLabel và formatIso xử lý múi giờ và null', () {
    expect(DateTimeUtils.utcOffsetLabel('Asia/Ho_Chi_Minh'), 'GMT+7');
    expect(DateTimeUtils.utcOffsetLabel('UTC'), 'GMT');
    expect(DateTimeUtils.formatIso(null), '—');
    expect(
      DateTimeUtils.formatIso('2026-12-20T23:30:00Z', mode: 'date'),
      '21/12/2026',
    );
  });
}
