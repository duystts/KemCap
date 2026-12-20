import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/assignment_dto.dart';

void main() {
  group('AssignmentDto', () {
    test('Parse JSON bài tập chưa nộp với dueAt UTC', () {
      final json = {
        'id': 'assign123',
        'sessionId': 'session456',
        'studentId': 'student789',
        'teacherId': 'teacher101',
        'title': 'Write an essay about your hobby',
        'instructions': 'At least 150 words',
        'dueAt': '2026-12-15T23:59:59Z',
        'status': 'PENDING',
      };

      final dto = AssignmentDto.fromJson(json);

      expect(dto.id, 'assign123');
      expect(dto.title, 'Write an essay about your hobby');
      expect(dto.dueAt, DateTime.utc(2026, 12, 15, 23, 59, 59));
      expect(dto.dueAt!.isUtc, isTrue);
      expect(dto.status, 'PENDING');
      expect(dto.submission, isNull);
    });

    test('Parse JSON bài tập đã chấm và chuẩn hóa DateTime về UTC', () {
      final json = {
        'id': 'assign123',
        'sessionId': 'session456',
        'studentId': 'student789',
        'teacherId': 'teacher101',
        'title': 'Grammar Exercise',
        'status': 'GRADED',
        'submission': {
          'textAnswer': 'My answer here...',
          'submittedAt': '2026-12-10T17:30:00+07:00',
          'late': false,
          'score': 8.5,
          'feedback': 'Good job!',
          'gradedBy': 'teacher101',
          'gradedAt': '2026-12-11T09:00:00Z',
        },
      };

      final dto = AssignmentDto.fromJson(json);

      expect(dto.status, 'GRADED');
      expect(dto.submission, isNotNull);
      expect(
        dto.submission!.submittedAt,
        DateTime.utc(2026, 12, 10, 10, 30, 0),
      );
      expect(dto.submission!.submittedAt.isUtc, isTrue);
      expect(dto.submission!.gradedAt, DateTime.utc(2026, 12, 11, 9, 0, 0));
      expect(dto.submission!.score, 8.5);
      expect(dto.submission!.feedback, 'Good job!');
      expect(dto.submission!.late, isFalse);
    });

    test('Fail-closed khi thiếu trường bắt buộc hoặc sai định dạng timestamp', () {
      expect(
        () => AssignmentDto.fromJson({'id': 'a1', 'status': 'PENDING'}),
        throwsFormatException,
      );
      expect(
        () => AssignmentSubmission.fromJson({
          'textAnswer': 'ans',
          'submittedAt': 'not-a-date',
          'late': false,
        }),
        throwsFormatException,
      );
    });

    test('toJson() xuất ISO-8601 UTC', () {
      final submission = AssignmentSubmission(
        textAnswer: 'My answer',
        submittedAt: DateTime.utc(2026, 12, 10, 10, 0, 0),
        late: false,
        score: 9.5,
      );

      final json = submission.toJson();

      expect(json['textAnswer'], 'My answer');
      expect(json['submittedAt'], '2026-12-10T10:00:00.000Z');
      expect(json['late'], isFalse);
      expect(json['score'], 9.5);
      expect(json.containsKey('feedback'), isFalse);
    });
  });
}
