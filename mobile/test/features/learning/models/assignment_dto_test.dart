import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/assignment_dto.dart';

void main() {
  group('AssignmentDto', () {
    test('Parse JSON bài tập chưa nộp', () {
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
      expect(dto.status, 'PENDING');
      expect(dto.submission, null);
    });

    test('Parse JSON bài tập đã chấm', () {
      final json = {
        'id': 'assign123',
        'sessionId': 'session456',
        'studentId': 'student789',
        'teacherId': 'teacher101',
        'title': 'Grammar Exercise',
        'status': 'GRADED',
        'submission': {
          'textAnswer': 'My answer here...',
          'submittedAt': '2026-12-10T10:30:00Z',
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
      expect(dto.submission!.score, 8.5);
      expect(dto.submission!.feedback, 'Good job!');
      expect(dto.submission!.late, false);
    });

    test('Parse JSON với fields null', () {
      final json = {
        'id': 'assign123',
        'sessionId': 'session456',
        'studentId': 'student789',
        'teacherId': 'teacher101',
        'title': 'Simple task',
        'status': 'PENDING',
      };

      final dto = AssignmentDto.fromJson(json);

      expect(dto.instructions, null);
      expect(dto.dueAt, null);
      expect(dto.submission, null);
    });
  });

  group('AssignmentSubmission', () {
    test('Parse submission đầy đủ', () {
      final json = {
        'textAnswer': 'Complete answer',
        'submittedAt': '2026-12-10T10:00:00Z',
        'late': true,
        'score': 7.0,
        'feedback': 'Could be better',
        'gradedBy': 'teacher123',
        'gradedAt': '2026-12-11T14:00:00Z',
      };

      final submission = AssignmentSubmission.fromJson(json);

      expect(submission.textAnswer, 'Complete answer');
      expect(submission.late, true);
      expect(submission.score, 7.0);
      expect(submission.feedback, 'Could be better');
    });

    test('toJson() conversion', () {
      final submission = AssignmentSubmission(
        textAnswer: 'My answer',
        submittedAt: '2026-12-10T10:00:00Z',
        late: false,
        score: 9.5,
      );

      final json = submission.toJson();

      expect(json['textAnswer'], 'My answer');
      expect(json['late'], false);
      expect(json['score'], 9.5);
      expect(json['feedback'], null);
    });
  });
}
