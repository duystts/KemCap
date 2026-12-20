import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/proficiency_dto.dart';

void main() {
  group('ProficiencyDto', () {
    test('Parse đầy đủ current, history và preliminary khớp Backend', () {
      final json = {
        'current': {
          'id': 'asmt-1',
          'type': 'PLACEMENT',
          'assessedBy': 'teacher-1',
          'assessedAt': '2026-12-01',
          'listening': 'B1',
          'speaking': 'A2',
          'reading': 'B1',
          'writing': 'A2',
          'grammarVocab': 'B1',
          'notes': 'Cần cải thiện phản xạ nói',
          'recordedAt': '2026-12-01T09:30:00Z',
        },
        'history': [
          {
            'id': 'asmt-1',
            'type': 'PLACEMENT',
            'assessedBy': 'teacher-1',
            'assessedAt': '2026-12-01',
            'listening': 'B1',
            'speaking': 'A2',
            'reading': 'B1',
            'writing': 'A2',
            'grammarVocab': 'B1',
            'recordedAt': '2026-12-01T09:30:00Z',
          },
        ],
        'needsConsulting': false,
        'preliminary': {
          'attemptId': 'att-1',
          'submittedAt': '2026-11-28T14:00:00Z',
          'status': 'GRADED',
          'overallCefr': 'B1',
          'skills': [
            {'skill': 'LISTENING', 'cefr': 'B1', 'pending': false},
            {'skill': 'WRITING', 'cefr': null, 'pending': true},
          ],
          'weakTopics': [
            {
              'topicId': 'top-1',
              'name': 'Conditionals',
              'wrong': 3,
              'total': 4,
            },
          ],
          'vocabLevel': 'A2',
        },
      };

      final dto = ProficiencyDto.fromJson(json);

      expect(dto.current, isNotNull);
      expect(dto.current!.assessedAt, '2026-12-01');
      expect(dto.current!.recordedAt, DateTime.utc(2026, 12, 1, 9, 30, 0));
      expect(dto.current!.listening, 'B1');
      expect(dto.history.length, 1);
      expect(dto.needsConsulting, isFalse);
      expect(dto.preliminary, isNotNull);
      expect(dto.preliminary!.attemptId, 'att-1');
      expect(
        dto.preliminary!.submittedAt,
        DateTime.utc(2026, 11, 28, 14, 0, 0),
      );
      expect(dto.preliminary!.skills.length, 2);
      expect(dto.preliminary!.skills[1].pending, isTrue);
      expect(dto.preliminary!.weakTopics.first.wrong, 3);
      expect(dto.preliminary!.vocabLevel, 'A2');

      final serialized = dto.toJson();
      expect(
        (serialized['current'] as Map)['recordedAt'],
        '2026-12-01T09:30:00.000Z',
      );
      expect(
        (serialized['current'] as Map).containsKey('studentId'),
        isFalse,
      );
    });

    test('Parse khi chưa có đánh giá (current=null, preliminary=null)', () {
      final dto = ProficiencyDto.fromJson({
        'current': null,
        'history': <dynamic>[],
        'needsConsulting': true,
        'preliminary': null,
      });

      expect(dto.current, isNull);
      expect(dto.history, isEmpty);
      expect(dto.needsConsulting, isTrue);
      expect(dto.preliminary, isNull);
    });

    test('Fail-closed khi AssessmentItem thiếu trường CEFR hoặc recordedAt', () {
      expect(
        () => AssessmentItem.fromJson({
          'id': 'a1',
          'type': 'PERIODIC',
          'assessedBy': 't1',
          'assessedAt': '2026-12-01',
          'listening': 'B1',
          'speaking': 'B1',
          'reading': 'B1',
          'writing': 'B1',
          // thiếu grammarVocab & recordedAt
        }),
        throwsFormatException,
      );
    });
  });
}
