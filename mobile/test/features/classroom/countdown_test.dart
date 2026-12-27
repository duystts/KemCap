import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/classroom/utils/countdown.dart';

void main() {
  group('roomOpensAt', () {
    test('trừ đúng 10 phút và trả về UTC', () {
      final startsAt = DateTime.parse('2026-12-25T10:00:00Z');
      final opens = roomOpensAt(startsAt);
      expect(opens.isUtc, isTrue);
      expect(opens, DateTime.parse('2026-12-25T09:50:00Z'));
    });
  });

  group('formatCountdown', () {
    test('trả chuỗi rỗng khi <= 0', () {
      expect(formatCountdown(Duration.zero), '');
      expect(formatCountdown(const Duration(seconds: -5)), '');
    });

    test('định dạng phút giây và làm tròn lên theo giây', () {
      expect(
        formatCountdown(const Duration(minutes: 5, seconds: 30)),
        '05 phút 30 giây',
      );
      expect(
        formatCountdown(const Duration(milliseconds: 1200)),
        '00 phút 02 giây',
      );
    });

    test('định dạng giờ phút', () {
      expect(
        formatCountdown(const Duration(hours: 2, minutes: 15)),
        '02 giờ 15 phút',
      );
    });

    test('định dạng ngày giờ phút', () {
      expect(
        formatCountdown(const Duration(days: 1, hours: 3, minutes: 20)),
        '1 ngày 03 giờ 20 phút',
      );
    });
  });
}
