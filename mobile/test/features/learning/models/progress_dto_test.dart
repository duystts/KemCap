import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/progress_dto.dart';

void main() {
  group('ProgressDto', () {
    test('Parse đầy đủ skillSeries (int?), recentReports (có scores) và testResults', () {
      final json = {
        'skillSeries': [
          {
            'sessionId': 'ses-1',
            'date': '2026-12-10',
            'listening': 4,
            'speaking': 5,
            'reading': 3,
            'writing': null,
            'grammarVocab': 4,
          },
        ],
        'pathCompletion': 60,
        'recentReports': [
          {
            'sessionId': 'ses-1',
            'sessionEndsAt': '2026-12-10T10:00:00Z',
            'submittedAt': '2026-12-10T11:30:00Z',
            'scores': {
              'listening': 4,
              'speaking': 5,
              'reading': 3,
              'grammarVocab': 4,
            },
            'comment': 'Tiến bộ rõ rệt',
          },
        ],
        'testResults': [
          {
            'assignmentId': 'ta-1',
            'title': 'Midterm Test',
            'submittedAt': '2026-12-09T15:00:00Z',
            'score10': 8.5,
            'late': false,
          },
        ],
      };

      final dto = ProgressDto.fromJson(json);

      expect(dto.pathCompletion, 60);
      expect(dto.skillSeries.length, 1);
      expect(dto.skillSeries.first.date, '2026-12-10');
      expect(dto.skillSeries.first.listening, 4);
      expect(dto.skillSeries.first.writing, isNull);

      expect(dto.recentReports.length, 1);
      expect(
        dto.recentReports.first.sessionEndsAt,
        DateTime.utc(2026, 12, 10, 10, 0, 0),
      );
      expect(
        dto.recentReports.first.submittedAt,
        DateTime.utc(2026, 12, 10, 11, 30, 0),
      );
      expect(dto.recentReports.first.scores?.speaking, 5);
      expect(dto.recentReports.first.comment, 'Tiến bộ rõ rệt');

      expect(dto.testResults.length, 1);
      expect(dto.testResults.first.score10, 8.5);
      expect(
        dto.testResults.first.submittedAt,
        DateTime.utc(2026, 12, 9, 15, 0, 0),
      );

      final roundTrip = dto.toJson();
      expect(
        ((roundTrip['recentReports'] as List).first as Map)['scores'],
        {'listening': 4, 'speaking': 5, 'reading': 3, 'grammarVocab': 4},
      );
    });

    test('Fail-closed khi SkillPoint nhận double hoặc thiếu trường bắt buộc', () {
      expect(
        () => SkillPoint.fromJson({
          'sessionId': 'ses-1',
          'date': '2026-12-10',
          'listening': 4.5,
        }),
        throwsFormatException,
      );
      expect(
        () => ProgressDto.fromJson({'skillSeries': <dynamic>[]}),
        throwsFormatException,
      );
    });
  });
}
