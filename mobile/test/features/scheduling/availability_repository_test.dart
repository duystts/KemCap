import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/scheduling/data/availability_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/availability_dto.dart';

class _MockAdapter implements HttpClientAdapter {
  _MockAdapter(this.statusCode, this.body);

  final int statusCode;
  final Object? body;
  late RequestOptions request;

  @override
  void close({bool force = false}) {}

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<List<int>>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    request = options;
    return ResponseBody.fromString(
      body == null ? '' : jsonEncode(body),
      statusCode,
      headers: {
        Headers.contentTypeHeader: ['application/json'],
      },
    );
  }
}

void main() {
  const rulesPath = '/teachers/t1/availability';
  const exceptionsPath = '/teachers/t1/availability/exceptions';
  const rule = AvailabilityRuleDto(
    dayOfWeek: AvailabilityDayOfWeek.monday,
    startTime: '08:00',
    endTime: '10:00',
  );
  const request = AvailabilityExceptionRequest(
    date: '2026-12-25',
    reason: 'Nghỉ lễ',
  );

  (AvailabilityRepository, _MockAdapter) create(int status, Object? body) {
    final adapter = _MockAdapter(status, body);
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080/api/v1'))
      ..httpClientAdapter = adapter;
    return (AvailabilityRepository(dio), adapter);
  }

  test('fetchRules gọi GET và parse danh sách khung giờ', () async {
    final (repo, adapter) = create(200, [rule.toJson()]);
    expect(await repo.fetchRules('t1'), [rule]);
    expect(adapter.request.method, 'GET');
    expect(adapter.request.path, rulesPath);
  });

  test('saveRules gọi PUT với toàn bộ khung giờ', () async {
    final (repo, adapter) = create(200, [rule.toJson()]);
    expect(await repo.saveRules('t1', const [rule]), [rule]);
    expect(adapter.request.method, 'PUT');
    expect(adapter.request.path, rulesPath);
    expect(adapter.request.data, [rule.toJson()]);
  });

  test('fetchExceptions gọi GET và parse ngày nghỉ', () async {
    final (repo, adapter) = create(200, [
      {'id': 'ex1', 'date': '2026-12-25', 'startTime': null, 'endTime': null},
    ]);
    final exs = await repo.fetchExceptions('t1');
    expect(exs.single.id, 'ex1');
    expect(exs.single.isFullDay, isTrue);
    expect(adapter.request.method, 'GET');
    expect(adapter.request.path, exceptionsPath);
  });

  test('addException gọi POST với body ngày nghỉ', () async {
    final (repo, adapter) = create(201, {'id': 'ex1', 'date': '2026-12-25'});
    expect((await repo.addException('t1', request)).id, 'ex1');
    expect(adapter.request.method, 'POST');
    expect(adapter.request.path, exceptionsPath);
    expect(adapter.request.data, request.toJson());
  });

  test('deleteException gọi DELETE đúng id và nhận 204', () async {
    final (repo, adapter) = create(204, null);
    await repo.deleteException('t1', 'ex1');
    expect(adapter.request.method, 'DELETE');
    expect(adapter.request.path, '$exceptionsPath/ex1');
  });

  test('409 có sessions rỗng ném ApiError giữ nguyên code và details', () {
    final (repo, _) = create(409, {
      'code': 'EXCEPTION_OVERLAPS_SESSIONS',
      'sessions': <Object>[],
    });
    expect(
      repo.addException('t1', request),
      throwsA(
        isA<ApiError>()
            .having((e) => e.status, 'status', 409)
            .having((e) => e.code, 'code', 'EXCEPTION_OVERLAPS_SESSIONS')
            .having((e) => e.details['sessions'], 'sessions', isEmpty),
      ),
    );
  });

  final calls = <String, Future<Object?> Function(AvailabilityRepository)>{
    'fetchRules': (r) => r.fetchRules('t1'),
    'saveRules': (r) => r.saveRules('t1', const [rule]),
    'fetchExceptions': (r) => r.fetchExceptions('t1'),
    'addException': (r) => r.addException('t1', request),
    'deleteException': (r) => r.deleteException('t1', 'ex1'),
  };
  for (final MapEntry(key: name, value: call) in calls.entries) {
    test('$name đổi DioException thành ApiError', () {
      final (repo, _) = create(403, {'code': 'FORBIDDEN'});
      expect(
        call(repo),
        throwsA(isA<ApiError>().having((e) => e.code, 'code', 'FORBIDDEN')),
      );
    });
  }
}
