import 'dart:convert';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/learning/data/learning_repository.dart';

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
  });
}
