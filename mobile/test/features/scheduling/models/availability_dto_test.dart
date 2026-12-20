import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/scheduling/models/availability_dto.dart';

void main() {
  group('AvailabilityRuleDto & AvailabilityDayOfWeek', () {
    test('ánh xạ đủ 7 thứ tiếng Việt và hỗ trợ HH:mm / HH:mm:ss từ Spring LocalTime', () {
      expect(AvailabilityDayOfWeek.monday.label, 'Thứ Hai');
      expect(AvailabilityDayOfWeek.sunday.label, 'Chủ Nhật');

      final fromSeconds = AvailabilityRuleDto.fromJson(<String, dynamic>{
        'dayOfWeek': 'MONDAY',
        'startTime': '08:00:00',
        'endTime': '12:00:00',
      });
      final fromHm = AvailabilityRuleDto.fromJson(<String, dynamic>{
        'dayOfWeek': 'monday',
        'startTime': '08:00',
        'endTime': '12:00',
      });

      expect(fromSeconds.dayOfWeek, AvailabilityDayOfWeek.monday);
      expect(fromSeconds.startHm, '08:00');
      expect(fromSeconds.endHm, '12:00');
      expect(fromSeconds, fromHm);
      expect(
        AvailabilityRuleDto.fromJson(fromHm.toJson()),
        fromHm,
      );
    });

    test('fail-closed khi dayOfWeek lạ hoặc giờ sai định dạng', () {
      expect(
        () => AvailabilityRuleDto.fromJson(<String, dynamic>{
          'dayOfWeek': 'FUNDAAY',
          'startTime': '08:00',
          'endTime': '12:00',
        }),
        throwsFormatException,
      );

      expect(
        () => AvailabilityRuleDto.fromJson(<String, dynamic>{
          'dayOfWeek': 'TUESDAY',
          'startTime': '25:00',
          'endTime': '26:00',
        }),
        throwsFormatException,
      );
    });
  });

  group('AvailabilityExceptionDto & OverlappingSessionDto', () {
    test('parse nghỉ cả ngày và nghỉ theo khung giờ kèm request body', () {
      final fullDay = AvailabilityExceptionDto.fromJson(<String, dynamic>{
        'id': 'ex-1',
        'date': '2026-12-25',
        'startTime': null,
        'endTime': null,
        'reason': 'Nghỉ lễ',
      });

      expect(fullDay.isFullDay, isTrue);
      expect(fullDay.startHm, isNull);
      expect(fullDay.reason, 'Nghỉ lễ');
      expect(AvailabilityExceptionDto.fromJson(fullDay.toJson()), fullDay);

      final partial = AvailabilityExceptionDto.fromJson(<String, dynamic>{
        'id': 'ex-2',
        'date': '2026-12-26',
        'startTime': '13:30:00',
        'endTime': '17:00:00',
        'reason': null,
      });

      expect(partial.isFullDay, isFalse);
      expect(partial.startHm, '13:30');
      expect(partial.endHm, '17:00');

      const req = AvailabilityExceptionRequest(
        date: '2026-12-30',
        reason: 'Việc cá nhân',
      );
      expect(req.toJson(), {
        'date': '2026-12-30',
        'startTime': null,
        'endTime': null,
        'reason': 'Việc cá nhân',
      });
    });

    test('fail-closed khi ngày nghỉ chỉ có startTime mà thiếu endTime', () {
      expect(
        () => AvailabilityExceptionDto.fromJson(<String, dynamic>{
          'date': '2026-12-26',
          'startTime': '13:30',
          'endTime': null,
        }),
        throwsFormatException,
      );
    });

    test('listFromDetails trích xuất đúng sessions từ 409 EXCEPTION_OVERLAPS_SESSIONS', () {
      final overlaps = OverlappingSessionDto.listFromDetails(<String, dynamic>{
        'sessions': [
          {
            'id': 'ses-99',
            'studentId': 'stu-1',
            'startsAt': '2026-12-26T14:00:00+07:00',
            'endsAt': '2026-12-26T15:00:00+07:00',
          },
        ],
      });

      expect(overlaps, hasLength(1));
      expect(overlaps.first.id, 'ses-99');
      expect(overlaps.first.studentId, 'stu-1');
      expect(overlaps.first.startsAt, DateTime.utc(2026, 12, 26, 7));
      expect(overlaps.first.endsAt, DateTime.utc(2026, 12, 26, 8));
      expect(
        OverlappingSessionDto.fromJson(overlaps.first.toJson()),
        overlaps.first,
      );

      expect(OverlappingSessionDto.listFromDetails(const {}), isEmpty);
    });
  });
}
