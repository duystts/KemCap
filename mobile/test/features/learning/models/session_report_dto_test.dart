import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/session_report_dto.dart';

void main() {
  group('SessionReportDto', () {
    test('Parse phiếu SUBMITTED với teacherAssigned=true và scores int 1..5', () {
      final json = {
        'id': 'rep-1',
        'sessionId': 'ses-1',
        'teacherId': 't-1',
        'studentId': 's-1',
        'status': 'SUBMITTED',
        'sessionEndsAt': '2026-12-10T10:00:00Z',
        'dueAt': '2026-12-11T10:00:00Z',
        'overdue': false,
        'onTime': true,
        'taughtTopicIds': ['topic-1', 'topic-2'],
        'scores': {
          'listening': 4,
          'speaking': 5,
          'reading': 3,
          'writing': 4,
          'grammarVocab': 4,
        },
        'comment': 'Học viên phản xạ tốt',
        'submittedAt': '2026-12-10T12:00:00Z',
        'teacherAssigned': true,
      };

      final dto = SessionReportDto.fromJson(json);

      expect(dto.id, 'rep-1');
      expect(dto.status, 'SUBMITTED');
      expect(dto.teacherAssigned, isTrue);
      expect(dto.sessionEndsAt, DateTime.utc(2026, 12, 10, 10, 0, 0));
      expect(dto.dueAt, DateTime.utc(2026, 12, 11, 10, 0, 0));
      expect(dto.submittedAt, DateTime.utc(2026, 12, 10, 12, 0, 0));
      expect(dto.taughtTopicIds, ['topic-1', 'topic-2']);
      expect(dto.scores?.listening, 4);
      expect(dto.scores?.speaking, 5);
    });

    test('Parse phiếu CLOSED với teacherAssigned=false, closeReason, closedAt', () {
      final json = {
        'id': 'rep-2',
        'sessionId': 'ses-2',
        'teacherId': 't-old',
        'studentId': 's-1',
        'status': 'CLOSED',
        'sessionEndsAt': '2026-12-01T10:00:00Z',
        'dueAt': '2026-12-02T10:00:00Z',
        'overdue': true,
        'taughtTopicIds': <String>[],
        'teacherAssigned': false,
        'closeReason': 'Giáo viên không còn phụ trách học viên',
        'closedAt': '2026-12-05T08:30:00Z',
      };

      final dto = SessionReportDto.fromJson(json);

      expect(dto.status, 'CLOSED');
      expect(dto.teacherAssigned, isFalse);
      expect(dto.overdue, isTrue);
      expect(dto.closeReason, 'Giáo viên không còn phụ trách học viên');
      expect(dto.closedAt, DateTime.utc(2026, 12, 5, 8, 30, 0));
      expect(dto.scores, isNull);
    });

    test('Fail-closed khi thiếu teacherAssigned', () {
      final json = {
        'id': 'rep-3',
        'sessionId': 'ses-3',
        'teacherId': 't-1',
        'studentId': 's-1',
        'status': 'PENDING',
        'sessionEndsAt': '2026-12-10T10:00:00Z',
        'dueAt': '2026-12-11T10:00:00Z',
        'overdue': false,
        'taughtTopicIds': <String>[],
      };

      expect(() => SessionReportDto.fromJson(json), throwsFormatException);
    });

    test('Fail-closed khi ReportScores nhận double thay vì int', () {
      expect(
        () => ReportScores.fromJson({'listening': 4.5}),
        throwsFormatException,
      );
    });
  });

  group('ReportListItem', () {
    test('Parse JSON GET /api/v1/session-reports thành công', () {
      final json = {
        'sessionId': 'ses-1',
        'teacherId': 't-1',
        'teacherName': 'Cô Lan',
        'studentId': 's-1',
        'studentName': 'Nguyễn Văn A',
        'status': 'PENDING',
        'sessionEndsAt': '2026-12-10T10:00:00Z',
        'dueAt': '2026-12-11T10:00:00Z',
        'overdue': false,
        'onTime': null,
      };

      final item = ReportListItem.fromJson(json);

      expect(item.sessionId, 'ses-1');
      expect(item.teacherName, 'Cô Lan');
      expect(item.studentName, 'Nguyễn Văn A');
      expect(item.status, 'PENDING');
      expect(item.sessionEndsAt, DateTime.utc(2026, 12, 10, 10, 0, 0));
      expect(item.onTime, isNull);

      final roundTrip = item.toJson();
      expect(roundTrip['sessionEndsAt'], '2026-12-10T10:00:00.000Z');
      expect(roundTrip['studentName'], 'Nguyễn Văn A');
    });
  });
}
