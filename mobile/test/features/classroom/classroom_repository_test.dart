import 'dart:convert';
import 'dart:typed_data';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/config/env.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/classroom/data/classroom_repository.dart';
import 'package:kemcap_mobile/features/classroom/models/join_info_dto.dart';

class _StubAdapter implements HttpClientAdapter {
  _StubAdapter(this.handler);

  final Future<ResponseBody> Function(RequestOptions options) handler;

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) => handler(options);

  @override
  void close({bool force = false}) {}
}

ResponseBody _jsonBody(Object data, int statusCode) {
  return ResponseBody.fromString(
    jsonEncode(data),
    statusCode,
    headers: {
      Headers.contentTypeHeader: [Headers.jsonContentType],
    },
  );
}

void main() {
  group('Env.classroomWebUrl', () {
    test('tạo URL phòng học web từ webBaseUrl', () {
      expect(
        Env.classroomWebUrl('ses-123'),
        endsWith('/sessions/ses-123/classroom'),
      );
    });

    test('encode sessionId có ký tự đặc biệt', () {
      expect(
        Env.classroomWebUrl('ses 1/2'),
        endsWith('/sessions/ses%201%2F2/classroom'),
      );
    });
  });

  group('JoinInfoDto', () {
    test('parse EXTERNAL và kiểm tra hasSafeExternalUrl', () {
      final safe = JoinInfoDto.fromJson({
        'kind': 'EXTERNAL',
        'url': 'https://meet.google.com/abc-defg-hij',
      });
      expect(safe.kind, JoinKind.external);
      expect(safe.hasSafeExternalUrl, isTrue);

      final httpUrl = JoinInfoDto.fromJson({
        'kind': 'EXTERNAL',
        'url': 'http://insecure.example.com/room',
      });
      expect(httpUrl.hasSafeExternalUrl, isFalse);

      final jsUrl = JoinInfoDto.fromJson({
        'kind': 'EXTERNAL',
        'url': 'javascript:alert(1)',
      });
      expect(jsUrl.hasSafeExternalUrl, isFalse);

      final spacedUrl = JoinInfoDto.fromJson({
        'kind': 'EXTERNAL',
        'url': 'https://meet.google.com/abc def',
      });
      expect(spacedUrl.hasSafeExternalUrl, isFalse);
    });

    test('parse EMBEDDED hợp lệ', () {
      final info = JoinInfoDto.fromJson({
        'kind': 'EMBEDDED',
        'serverUrl': 'wss://livekit.example.com',
        'token': 'jwt-token',
        'roomName': 'session-1',
      });
      expect(info.kind, JoinKind.embedded);
      expect(info.serverUrl, 'wss://livekit.example.com');
      expect(info.token, 'jwt-token');
      expect(info.roomName, 'session-1');
    });

    test('fail-closed khi thiếu trường bắt buộc hoặc kind lạ', () {
      expect(
        () => JoinInfoDto.fromJson({'kind': 'EXTERNAL'}),
        throwsFormatException,
      );
      expect(
        () => JoinInfoDto.fromJson({'kind': 'EMBEDDED', 'serverUrl': 'wss://a'}),
        throwsFormatException,
      );
      expect(
        () => JoinInfoDto.fromJson({'kind': 'OTHER', 'url': 'https://a.com'}),
        throwsFormatException,
      );
    });
  });

  group('ClassroomRepository.joinSession', () {
    Dio makeDio(Future<ResponseBody> Function(RequestOptions options) handler) {
      final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080/api/v1'));
      dio.httpClientAdapter = _StubAdapter(handler);
      return dio;
    }

    test('200 EXTERNAL', () async {
      RequestOptions? captured;
      final repo = ClassroomRepository(
        makeDio((options) async {
          captured = options;
          return _jsonBody({
            'kind': 'EXTERNAL',
            'url': 'https://meet.google.com/xyz',
          }, 200);
        }),
      );

      final result = await repo.joinSession('ses-1');
      expect(captured?.method, 'POST');
      expect(captured?.path, '/sessions/ses-1/join');
      expect(result.kind, JoinKind.external);
      expect(result.url, 'https://meet.google.com/xyz');
    });

    test('200 EMBEDDED', () async {
      final repo = ClassroomRepository(
        makeDio(
          (_) async => _jsonBody({
            'kind': 'EMBEDDED',
            'serverUrl': 'wss://lk.example.com',
            'token': 'tk',
            'roomName': 'room-ses-2',
          }, 200),
        ),
      );

      final result = await repo.joinSession('ses-2');
      expect(result.kind, JoinKind.embedded);
      expect(result.roomName, 'room-ses-2');
    });

    test('403 ROOM_NOT_OPEN -> ApiError', () async {
      final repo = ClassroomRepository(
        makeDio(
          (_) async => _jsonBody({
            'status': 403,
            'code': 'ROOM_NOT_OPEN',
          }, 403),
        ),
      );

      await expectLater(
        () => repo.joinSession('ses-3'),
        throwsA(
          isA<ApiError>()
              .having((e) => e.status, 'status', 403)
              .having((e) => e.code, 'code', 'ROOM_NOT_OPEN'),
        ),
      );
    });

    test('409 MEETING_URL_MISSING -> ApiError', () async {
      final repo = ClassroomRepository(
        makeDio(
          (_) async => _jsonBody({
            'status': 409,
            'code': 'MEETING_URL_MISSING',
          }, 409),
        ),
      );

      await expectLater(
        () => repo.joinSession('ses-4'),
        throwsA(
          isA<ApiError>()
              .having((e) => e.status, 'status', 409)
              .having((e) => e.code, 'code', 'MEETING_URL_MISSING'),
        ),
      );
    });

    test('404 NOT_FOUND -> ApiError', () async {
      final repo = ClassroomRepository(
        makeDio(
          (_) async => _jsonBody({
            'status': 404,
            'code': 'NOT_FOUND',
          }, 404),
        ),
      );

      await expectLater(
        () => repo.joinSession('ses-404'),
        throwsA(
          isA<ApiError>()
              .having((e) => e.status, 'status', 404)
              .having((e) => e.code, 'code', 'NOT_FOUND'),
        ),
      );
    });

    test('lỗi mạng -> ApiError(isNetworkError: true)', () async {
      final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080/api/v1'));
      dio.httpClientAdapter = _StubAdapter((options) async {
        throw DioException(
          requestOptions: options,
          type: DioExceptionType.connectionError,
        );
      });
      final repo = ClassroomRepository(dio);

      await expectLater(
        () => repo.joinSession('ses-net'),
        throwsA(
          isA<ApiError>().having((e) => e.isNetworkError, 'isNetworkError', true),
        ),
      );
    });
  });
}
