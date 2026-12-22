import 'dart:convert';
import 'dart:typed_data';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/scheduling/data/scheduling_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/scheduling_models.dart';

typedef _AdapterHandler = Future<ResponseBody> Function(RequestOptions options);

class _MockAdapter implements HttpClientAdapter {
  _MockAdapter(this.handler);

  final _AdapterHandler handler;

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) => handler(options);

  @override
  void close({bool force = false}) {}
}

ResponseBody _jsonResponse(Object body, {int statusCode = 200}) {
  return ResponseBody.fromString(
    jsonEncode(body),
    statusCode,
    headers: const {
      Headers.contentTypeHeader: ['application/json; charset=utf-8'],
    },
  );
}

Dio _createDio(_AdapterHandler handler) {
  final dio = Dio(BaseOptions(baseUrl: 'https://api.kemcap.test/api/v1'));
  dio.httpClientAdapter = _MockAdapter(handler);
  return dio;
}

Map<String, dynamic> _sessionJson({
  String id = 'ses-1',
  String status = 'BOOKED',
  String startsAt = '2026-12-21T12:00:00Z',
  String endsAt = '2026-12-21T13:00:00Z',
}) {
  return <String, dynamic>{
    'id': id,
    'enrollmentId': 'enr-1',
    'teacherId': 'tch-1',
    'studentId': 'stu-1',
    'startsAt': startsAt,
    'endsAt': endsAt,
    'status': status,
    'version': 1,
  };
}

Map<String, dynamic> _enrollmentJson({
  String id = 'enr-1',
  String status = 'ACTIVE',
  int sessionsRemaining = 8,
  int durationMonths = 3,
}) {
  return <String, dynamic>{
    'id': id,
    'studentId': 'stu-1',
    'teacherId': 'tch-1',
    'packageId': 'pkg-1',
    'sessionsTotal': 12,
    'sessionsReserved': 1,
    'sessionsConsumed': 3,
    'sessionsRemaining': sessionsRemaining,
    'sessionMinutes': 60,
    'priceVnd': 3000000,
    'status': status,
    'source': 'SELF',
    'durationMonths': durationMonths,
    'version': 2,
  };
}

Map<String, dynamic> _feedbackJson({
  String sessionId = 'ses-1',
  int stars = 5,
  String? comment = 'Rất tốt',
}) {
  return <String, dynamic>{
    'sessionId': sessionId,
    'studentId': 'stu-1',
    'teacherId': 'tch-1',
    'stars': stars,
    'comment': comment,
    'createdAt': '2026-12-20T10:00:00Z',
  };
}

void main() {
  group('SchedulingRepository - đọc dữ liệu', () {
    test('fetchStudentStatus parse đúng prospect và pendingPackageName', () async {
      RequestOptions? captured;
      final repo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse({
            'prospect': true,
            'pendingSelfEnrollmentId': 'enr-pending',
            'pendingPackageName': 'IELTS Cơ bản',
          });
        }),
      );

      final result = await repo.fetchStudentStatus();

      expect(captured?.method, 'GET');
      expect(captured?.path, '/me/student-status');
      expect(result.prospect, isTrue);
      expect(result.pendingSelfEnrollmentId, 'enr-pending');
      expect(result.pendingPackageName, 'IELTS Cơ bản');
    });

    test('fetchStudentStatus ném FormatException khi payload không phải object', () async {
      final repo = SchedulingRepository(
        _createDio((_) async => _jsonResponse(['bad'])),
      );

      await expectLater(repo.fetchStudentStatus(), throwsFormatException);
    });

    test('fetchEnrollments truyền đủ query params và parse durationMonths', () async {
      RequestOptions? captured;
      final repo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse([_enrollmentJson(durationMonths: 6)]);
        }),
      );

      final result = await repo.fetchEnrollments(
        studentId: 'stu-1',
        teacherId: 'tch-1',
        status: EnrollmentStatus.active,
        source: EnrollmentSource.self,
        teacherMissing: false,
      );

      expect(captured?.method, 'GET');
      expect(captured?.path, '/enrollments');
      expect(captured?.queryParameters, {
        'studentId': 'stu-1',
        'teacherId': 'tch-1',
        'status': 'ACTIVE',
        'source': 'SELF',
        'teacherMissing': false,
      });
      expect(result, hasLength(1));
      expect(result.first.durationMonths, 6);
    });

    test('fetchSessions chuẩn hóa from/to về UTC ISO-8601 và truyền filter', () async {
      RequestOptions? captured;
      final repo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse([_sessionJson()]);
        }),
      );

      final from = DateTime.parse('2026-12-20T07:00:00+07:00');
      final to = DateTime.parse('2026-12-27T07:00:00+07:00');

      final result = await repo.fetchSessions(
        from: from,
        to: to,
        teacherId: 'tch-1',
        studentId: 'stu-1',
        status: SessionStatus.booked,
        outcomePending: false,
        page: 1,
        size: 50,
      );

      expect(captured?.method, 'GET');
      expect(captured?.path, '/sessions');
      expect(captured?.queryParameters, {
        'from': '2026-12-20T00:00:00.000Z',
        'to': '2026-12-27T00:00:00.000Z',
        'teacherId': 'tch-1',
        'studentId': 'stu-1',
        'status': 'BOOKED',
        'outcomePending': false,
        'page': 1,
        'size': 50,
      });
      expect(result, hasLength(1));
      expect(result.first.id, 'ses-1');
    });

    test('fetchSession gọi GET /sessions/{id}', () async {
      RequestOptions? captured;
      final repo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse(_sessionJson(id: 'ses-99'));
        }),
      );

      final result = await repo.fetchSession('ses-99');

      expect(captured?.method, 'GET');
      expect(captured?.path, '/sessions/ses-99');
      expect(result.id, 'ses-99');
    });

    test('fetchMyFeedback gọi GET /session-feedback/mine', () async {
      RequestOptions? captured;
      final repo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse([_feedbackJson()]);
        }),
      );

      final result = await repo.fetchMyFeedback();

      expect(captured?.method, 'GET');
      expect(captured?.path, '/session-feedback/mine');
      expect(result.single.stars, 5);
    });

    test('fetchSlots truyền from/to UTC cho GET /enrollments/{id}/slots', () async {
      RequestOptions? captured;
      final repo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse([
            {
              'startsAt': '2026-12-21T12:00:00Z',
              'endsAt': '2026-12-21T13:00:00Z',
            },
          ]);
        }),
      );

      final slots = await repo.fetchSlots(
        enrollmentId: 'enr-1',
        from: DateTime.parse('2026-12-21T07:00:00+07:00'),
        to: DateTime.parse('2026-12-22T07:00:00+07:00'),
      );

      expect(captured?.method, 'GET');
      expect(captured?.path, '/enrollments/enr-1/slots');
      expect(captured?.queryParameters, {
        'from': '2026-12-21T00:00:00.000Z',
        'to': '2026-12-22T00:00:00.000Z',
      });
      expect(slots.single.durationMinutes, 60);
    });

    test('previewCancelSession gọi GET /sessions/{id}/cancel-preview', () async {
      RequestOptions? captured;
      final repo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse({
            'willConsume': true,
            'cutoffAt': '2026-12-20T12:00:00Z',
          });
        }),
      );

      final preview = await repo.previewCancelSession('ses-1');

      expect(captured?.method, 'GET');
      expect(captured?.path, '/sessions/ses-1/cancel-preview');
      expect(preview.willConsume, isTrue);
    });
  });

  group('SchedulingRepository - ghi dữ liệu & xử lý lỗi nghiệp vụ', () {
    test('submitFeedback trim comment và bỏ field khi chỉ có khoảng trắng', () async {
      final capturedBodies = <dynamic>[];
      final repo = SchedulingRepository(
        _createDio((options) async {
          capturedBodies.add(options.data);
          return _jsonResponse(_feedbackJson(stars: 4, comment: null), statusCode: 201);
        }),
      );

      await repo.submitFeedback(
        sessionId: 'ses-1',
        stars: 5,
        comment: '  Cô dạy rất hay  ',
      );
      await repo.submitFeedback(sessionId: 'ses-2', stars: 4, comment: '   ');

      expect(capturedBodies[0], {'stars': 5, 'comment': 'Cô dạy rất hay'});
      expect(capturedBodies[1], {'stars': 4});
    });

    test('submitFeedback trả Future.error khi stars ngoài 1..5 hoặc comment > 2000', () async {
      var called = false;
      final repo = SchedulingRepository(
        _createDio((_) async {
          called = true;
          return _jsonResponse(_feedbackJson());
        }),
      );

      await expectLater(
        repo.submitFeedback(sessionId: 'ses-1', stars: 0),
        throwsRangeError,
      );
      await expectLater(
        repo.submitFeedback(sessionId: 'ses-1', stars: 6),
        throwsRangeError,
      );
      await expectLater(
        repo.submitFeedback(
          sessionId: 'ses-1',
          stars: 5,
          comment: 'a' * 2001,
        ),
        throwsArgumentError,
      );

      Object? caughtAsync;
      await repo
          .submitFeedback(sessionId: 'ses-1', stars: 0)
          .catchError((Object e) {
            caughtAsync = e;
            return SessionFeedbackDto.fromJson(_feedbackJson());
          });
      expect(caughtAsync, isA<RangeError>());
      expect(called, isFalse);
    });

    test('submitFeedback map 409 FEEDBACK_EXISTS và 422 FEEDBACK_WINDOW_CLOSED', () async {
      final existsRepo = SchedulingRepository(
        _createDio(
          (_) async => _jsonResponse(
            {'code': 'FEEDBACK_EXISTS', 'detail': 'Conflict'},
            statusCode: 409,
          ),
        ),
      );
      await expectLater(
        existsRepo.submitFeedback(sessionId: 'ses-1', stars: 5),
        throwsA(
          isA<ApiError>()
              .having((e) => e.status, 'status', 409)
              .having((e) => e.code, 'code', 'FEEDBACK_EXISTS')
              .having(
                (e) => e.displayMessage,
                'displayMessage',
                'Bạn đã đánh giá buổi học này.',
              ),
        ),
      );

      final closedRepo = SchedulingRepository(
        _createDio(
          (_) async => _jsonResponse(
            {'code': 'FEEDBACK_WINDOW_CLOSED'},
            statusCode: 422,
          ),
        ),
      );
      await expectLater(
        closedRepo.submitFeedback(sessionId: 'ses-1', stars: 5),
        throwsA(
          isA<ApiError>()
              .having((e) => e.status, 'status', 422)
              .having((e) => e.code, 'code', 'FEEDBACK_WINDOW_CLOSED')
              .having(
                (e) => e.displayMessage,
                'displayMessage',
                'Đã quá 7 ngày nên không đánh giá được nữa.',
              ),
        ),
      );
    });

    test('bookSession gửi UTC startsAt và map 409 SLOT_TAKEN', () async {
      RequestOptions? captured;
      final okRepo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse(_sessionJson(), statusCode: 201);
        }),
      );

      final created = await okRepo.bookSession(
        enrollmentId: 'enr-1',
        startsAt: DateTime.parse('2026-12-21T19:00:00+07:00'),
      );
      expect(captured?.method, 'POST');
      expect(captured?.path, '/sessions');
      expect(captured?.data, {
        'enrollmentId': 'enr-1',
        'startsAt': '2026-12-21T12:00:00.000Z',
      });
      expect(created.id, 'ses-1');

      final conflictRepo = SchedulingRepository(
        _createDio(
          (_) async => _jsonResponse(
            {'code': 'SLOT_TAKEN', 'detail': 'Conflict'},
            statusCode: 409,
          ),
        ),
      );
      await expectLater(
        conflictRepo.bookSession(
          enrollmentId: 'enr-1',
          startsAt: DateTime.utc(2026, 12, 21, 12),
        ),
        throwsA(
          isA<ApiError>()
              .having((e) => e.status, 'status', 409)
              .having((e) => e.code, 'code', 'SLOT_TAKEN')
              .having(
                (e) => e.displayMessage,
                'displayMessage',
                'Khung giờ này vừa có người đặt, vui lòng chọn giờ khác.',
              ),
        ),
      );
    });

    test('cancelSession gửi body rỗng khi bỏ trống lý do và gửi reason khi có', () async {
      final capturedBodies = <dynamic>[];
      final repo = SchedulingRepository(
        _createDio((options) async {
          capturedBodies.add(options.data);
          return _jsonResponse(_sessionJson(status: 'CANCELLED_ON_TIME'));
        }),
      );

      await repo.cancelSession('ses-1');
      await repo.cancelSession('ses-2', reason: '   ');
      await repo.cancelSession('ses-3', reason: '  Bận công tác  ');

      expect(capturedBodies[0], isEmpty);
      expect(capturedBodies[1], isEmpty);
      expect(capturedBodies[2], {'reason': 'Bận công tác'});
    });

    test('rescheduleSession gửi UTC newStartsAt và map 409 CANCEL_WINDOW_PASSED & SLOT_TAKEN', () async {
      RequestOptions? captured;
      final okRepo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse(_sessionJson(id: 'ses-2'));
        }),
      );

      await okRepo.rescheduleSession(
        sessionId: 'ses-1',
        newStartsAt: DateTime.parse('2026-12-22T19:00:00+07:00'),
      );
      expect(captured?.method, 'POST');
      expect(captured?.path, '/sessions/ses-1/reschedule');
      expect(captured?.data, {'newStartsAt': '2026-12-22T12:00:00.000Z'});

      final windowRepo = SchedulingRepository(
        _createDio(
          (_) async => _jsonResponse(
            {'code': 'CANCEL_WINDOW_PASSED'},
            statusCode: 409,
          ),
        ),
      );
      await expectLater(
        windowRepo.rescheduleSession(
          sessionId: 'ses-1',
          newStartsAt: DateTime.utc(2026, 12, 22, 12),
        ),
        throwsA(
          isA<ApiError>()
              .having((e) => e.status, 'status', 409)
              .having((e) => e.code, 'code', 'CANCEL_WINDOW_PASSED')
              .having(
                (e) => e.displayMessage,
                'displayMessage',
                'Đã quá hạn chót nên không đổi lịch được. Bạn vẫn có thể hủy muộn.',
              ),
        ),
      );

      final slotRepo = SchedulingRepository(
        _createDio(
          (_) async => _jsonResponse({'code': 'SLOT_TAKEN'}, statusCode: 409),
        ),
      );
      await expectLater(
        slotRepo.rescheduleSession(
          sessionId: 'ses-1',
          newStartsAt: DateTime.utc(2026, 12, 22, 12),
        ),
        throwsA(
          isA<ApiError>()
              .having((e) => e.status, 'status', 409)
              .having((e) => e.code, 'code', 'SLOT_TAKEN'),
        ),
      );
    });

    test('recordOutcome gửi POST /sessions/{id}/outcome với outcome và note', () async {
      RequestOptions? captured;
      final repo = SchedulingRepository(
        _createDio((options) async {
          captured = options;
          return _jsonResponse(_sessionJson(status: 'COMPLETED'));
        }),
      );

      final updated = await repo.recordOutcome(
        sessionId: 'ses-1',
        outcome: SessionStatus.completed,
        note: '  Học viên tích cực  ',
      );

      expect(captured?.method, 'POST');
      expect(captured?.path, '/sessions/ses-1/outcome');
      expect(captured?.data, {
        'outcome': 'COMPLETED',
        'note': 'Học viên tích cực',
      });
      expect(updated.status, SessionStatus.completed);
    });

    test('lỗi mạng connectionError map sang ApiError NETWORK_ERROR', () async {
      final repo = SchedulingRepository(
        _createDio((options) async {
          throw DioException(
            requestOptions: options,
            type: DioExceptionType.connectionError,
          );
        }),
      );

      await expectLater(
        repo.fetchSessions(),
        throwsA(
          isA<ApiError>()
              .having((e) => e.code, 'code', 'NETWORK_ERROR')
              .having((e) => e.isNetworkError, 'isNetworkError', isTrue),
        ),
      );
    });
  });
}
