import 'dart:convert';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/learning/data/learning_repository.dart';
import 'package:kemcap_mobile/features/learning/models/session_report_dto.dart';

typedef _Handler = Future<ResponseBody> Function(RequestOptions options);

class _MockAdapter implements HttpClientAdapter {
  _MockAdapter(this.handler);

  final _Handler handler;

  @override
  void close({bool force = false}) {}

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<List<int>>? requestStream,
    Future<void>? cancelFuture,
  ) =>
      handler(options);
}

ResponseBody _jsonResponse(Object? data, {int statusCode = 200}) {
  return ResponseBody.fromString(
    jsonEncode(data),
    statusCode,
    headers: {
      Headers.contentTypeHeader: ['application/json'],
    },
  );
}

void main() {
  LearningRepository createRepo(_Handler handler) {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080/api/v1'));
    dio.httpClientAdapter = _MockAdapter(handler);
    return LearningRepository(dio: dio);
  }

  group('LearningRepository', () {
    test('fetchLearningPath trả về null khi API trả 404', () async {
      final repo = createRepo((options) async {
        expect(options.path, '/students/s-1/learning-path');
        return _jsonResponse(
          {'status': 404, 'code': 'NOT_FOUND', 'detail': 'Not found'},
          statusCode: 404,
        );
      });

      final path = await repo.fetchLearningPath('s-1');
      expect(path, isNull);
    });

    test('fetchLearningPath ném ApiError khi gặp lỗi 500', () async {
      final repo = createRepo((_) async {
        return _jsonResponse(
          {'status': 500, 'code': 'INTERNAL_ERROR'},
          statusCode: 500,
        );
      });

      await expectLater(
        repo.fetchLearningPath('s-1'),
        throwsA(isA<ApiError>().having((e) => e.status, 'status', 500)),
      );
    });

    test('fetchLearningPath & fetchArchivedPaths parse đúng DTO', () async {
      final repo = createRepo((options) async {
        if (options.path == '/students/s-1/learning-path') {
          return _jsonResponse({
            'id': 'p-1',
            'studentId': 's-1',
            'title': 'Active Path',
            'status': 'ACTIVE',
            'completionPercent': 40,
            'milestones': <dynamic>[],
          });
        }
        return _jsonResponse([
          {
            'id': 'p-old',
            'studentId': 's-1',
            'title': 'Old Path',
            'status': 'ARCHIVED',
            'completionPercent': 100,
            'archivedAt': '2026-12-01T00:00:00Z',
            'milestones': <dynamic>[],
          },
        ]);
      });

      final active = await repo.fetchLearningPath('s-1');
      final archived = await repo.fetchArchivedPaths('s-1');

      expect(active?.id, 'p-1');
      expect(archived.length, 1);
      expect(archived.first.status, 'ARCHIVED');
    });

    test('fetchProgress gọi đúng endpoint và parse ProgressDto', () async {
      final repo = createRepo((options) async {
        expect(options.method, 'GET');
        expect(options.path, '/students/s-1/progress');
        return _jsonResponse({
          'skillSeries': [
            {
              'sessionId': 'ses-1',
              'date': '2026-12-15',
              'listening': 4,
              'speaking': 3,
              'reading': 5,
              'writing': 4,
              'grammarVocab': 4,
            },
          ],
          'pathCompletion': 65,
          'recentReports': [
            {
              'sessionId': 'ses-1',
              'sessionEndsAt': '2026-12-15T10:00:00Z',
              'submittedAt': '2026-12-15T11:00:00Z',
              'comment': 'Tiến bộ tốt',
            },
          ],
          'testResults': [
            {
              'assignmentId': 'a-1',
              'title': 'Midterm',
              'submittedAt': '2026-12-16T08:00:00Z',
              'score10': 8.5,
              'late': false,
            },
          ],
        });
      });

      final progress = await repo.fetchProgress('s-1');
      expect(progress.pathCompletion, 65);
      expect(progress.skillSeries.length, 1);
      expect(progress.recentReports.first.sessionId, 'ses-1');
      expect(progress.testResults.first.score10, 8.5);
    });

    test('fetchProficiency gọi đúng endpoint và parse ProficiencyDto',
        () async {
      final repo = createRepo((options) async {
        expect(options.method, 'GET');
        expect(options.path, '/students/s-1/proficiency');
        return _jsonResponse({
          'current': {
            'id': 'as-1',
            'type': 'PERIODIC',
            'assessedBy': 't-1',
            'assessedAt': '2026-12-15',
            'listening': 'B1',
            'speaking': 'B1',
            'reading': 'B2',
            'writing': 'B1',
            'grammarVocab': 'B1',
            'notes': 'Cần luyện thêm phát âm',
            'recordedAt': '2026-12-15T12:00:00Z',
          },
          'history': <dynamic>[],
          'needsConsulting': true,
        });
      });

      final prof = await repo.fetchProficiency('s-1');
      expect(prof.current?.type, 'PERIODIC');
      expect(prof.current?.reading, 'B2');
      expect(prof.needsConsulting, isTrue);
    });

    test('fetchSessionReport gọi đúng endpoint và parse SessionReportDto',
        () async {
      final repo = createRepo((options) async {
        expect(options.method, 'GET');
        expect(options.path, '/sessions/ses-1/report');
        return _jsonResponse({
          'id': 'rep-1',
          'sessionId': 'ses-1',
          'teacherId': 't-1',
          'studentId': 's-1',
          'status': 'CLOSED',
          'sessionEndsAt': '2026-12-15T10:00:00Z',
          'dueAt': '2026-12-16T10:00:00Z',
          'overdue': false,
          'onTime': true,
          'taughtTopicIds': ['top-1'],
          'scores': {
            'listening': 4,
            'speaking': 5,
            'reading': 4,
            'writing': 3,
            'grammarVocab': 4,
          },
          'comment': 'Tập trung tốt',
          'teacherAssigned': true,
          'closeReason': 'Đã xác nhận',
        });
      });

      final report = await repo.fetchSessionReport('ses-1');
      expect(report.id, 'rep-1');
      expect(report.status, 'CLOSED');
      expect(report.scores?.speaking, 5);
      expect(report.closeReason, 'Đã xác nhận');
    });

    test('fetchAssignments truyền queryParameters và parse danh sách',
        () async {
      final repo = createRepo((options) async {
        expect(options.method, 'GET');
        expect(options.path, '/assignments');
        expect(options.queryParameters, {
          'studentId': 's-1',
          'status': 'SUBMITTED',
        });
        return _jsonResponse([
          {
            'id': 'a-1',
            'sessionId': 'ses-1',
            'studentId': 's-1',
            'teacherId': 't-1',
            'title': 'Essay 1',
            'status': 'SUBMITTED',
            'submission': {
              'textAnswer': 'Draft',
              'submittedAt': '2026-12-20T10:00:00Z',
              'late': true,
            },
          },
        ]);
      });

      final items = await repo.fetchAssignments(
        studentId: 's-1',
        status: 'SUBMITTED',
      );
      expect(items.length, 1);
      expect(items.first.submission?.late, isTrue);
    });

    test('submitAssignment gửi PUT textAnswer và parse kết quả', () async {
      final repo = createRepo((options) async {
        expect(options.method, 'PUT');
        expect(options.path, '/assignments/a-1/submission');
        expect(options.data, {'textAnswer': 'My answer'});
        return _jsonResponse({
          'id': 'a-1',
          'sessionId': 'ses-1',
          'studentId': 's-1',
          'teacherId': 't-1',
          'title': 'Essay',
          'status': 'SUBMITTED',
          'submission': {
            'textAnswer': 'My answer',
            'submittedAt': '2026-12-20T10:00:00Z',
            'late': false,
          },
        });
      });

      final updated = await repo.submitAssignment('a-1', 'My answer');
      expect(updated.status, 'SUBMITTED');
      expect(updated.submission?.textAnswer, 'My answer');
    });

    test('fetchSessionReports & submitSessionReport gọi đúng endpoint',
        () async {
      final repo = createRepo((options) async {
        if (options.method == 'GET') {
          expect(options.path, '/session-reports');
          expect(options.queryParameters, {'status': 'PENDING'});
          return _jsonResponse([
            {
              'sessionId': 'ses-1',
              'teacherId': 't-1',
              'studentId': 's-1',
              'studentName': 'Nguyễn Minh Anh',
              'status': 'PENDING',
              'sessionEndsAt': '2026-12-20T10:00:00Z',
              'dueAt': '2026-12-21T10:00:00Z',
              'overdue': false,
            },
          ]);
        }
        expect(options.method, 'PUT');
        expect(options.path, '/sessions/ses-1/report');
        expect(options.data, {
          'taughtTopicIds': <String>[],
          'completedTopicIds': <String>[],
          'scores': {'speaking': 4},
          'comment': 'Phát âm tiến bộ',
          'assignments': [
            {'title': 'Luyện nói Unit 2'},
          ],
        });
        return _jsonResponse({
          'id': 'rep-1',
          'sessionId': 'ses-1',
          'teacherId': 't-1',
          'studentId': 's-1',
          'status': 'SUBMITTED',
          'sessionEndsAt': '2026-12-20T10:00:00Z',
          'dueAt': '2026-12-21T10:00:00Z',
          'overdue': false,
          'onTime': true,
          'taughtTopicIds': <String>[],
          'scores': {'speaking': 4},
          'comment': 'Phát âm tiến bộ',
          'submittedAt': '2026-12-20T11:00:00Z',
          'teacherAssigned': false,
        });
      });

      final list = await repo.fetchSessionReports(status: 'PENDING');
      expect(list.single.studentName, 'Nguyễn Minh Anh');

      final submitted = await repo.submitSessionReport(
        'ses-1',
        const SubmitReportRequest(
          scores: ReportScores(speaking: 4),
          comment: ' Phát âm tiến bộ ',
          assignments: [NewAssignmentInput(title: ' Luyện nói Unit 2 ')],
        ),
      );
      expect(submitted.status, 'SUBMITTED');
      expect(submitted.teacherAssigned, isFalse);
    });

    test('fetchStudents & gradeAssignment kiểm bước điểm 0.5 trước khi gửi',
        () async {
      var httpCalls = 0;
      final repo = createRepo((options) async {
        httpCalls++;
        if (options.path == '/students') {
          expect(options.queryParameters, {
            'q': 'Anh',
            'needsConsulting': true,
          });
          return _jsonResponse([
            {
              'id': 's-1',
              'fullName': 'Nguyễn Minh Anh',
              'email': 'student1@demo.local',
              'status': 'ACTIVE',
              'selfReportedLevel': 'B1',
              'teacherIds': ['t-1'],
              'needsConsulting': true,
            },
          ]);
        }
        expect(options.method, 'POST');
        expect(options.path, '/assignments/a-1/grade');
        expect(options.data, {'score': 8.5, 'feedback': 'Bài viết rõ ý'});
        return _jsonResponse({
          'id': 'a-1',
          'sessionId': 'ses-1',
          'studentId': 's-1',
          'teacherId': 't-1',
          'title': 'Essay 1',
          'status': 'GRADED',
          'submission': {
            'textAnswer': 'My essay',
            'submittedAt': '2026-12-20T10:00:00Z',
            'late': false,
            'score': 8.5,
            'feedback': 'Bài viết rõ ý',
          },
        });
      });

      final students = await repo.fetchStudents(
        q: ' Anh ',
        needsConsulting: true,
      );
      expect(students.single.selfReportedLevel, 'B1');
      expect(httpCalls, 1);

      await expectLater(
        repo.gradeAssignment('a-1', score: 8.3),
        throwsArgumentError,
      );
      expect(httpCalls, 1);

      final graded = await repo.gradeAssignment(
        'a-1',
        score: 8.5,
        feedback: ' Bài viết rõ ý ',
      );
      expect(graded.status, 'GRADED');
      expect(graded.submission?.score, 8.5);
      expect(httpCalls, 2);
    });
  });
}
