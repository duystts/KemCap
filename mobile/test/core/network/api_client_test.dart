import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_client.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/core/storage/token_storage.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';

class _FakeTokenStorage extends TokenStorage {
  _FakeTokenStorage({this.accessToken, this.refreshToken, this.user});

  String? accessToken;
  String? refreshToken;
  UserSummary? user;
  bool cleared = false;

  @override
  Future<String?> readAccessToken() async => accessToken;

  @override
  Future<String?> readRefreshToken() async => refreshToken;

  @override
  Future<UserSummary?> readUser() async => user;

  @override
  Future<void> saveTokens({
    required String accessToken,
    String? refreshToken,
  }) async {
    this.accessToken = accessToken;
    if (refreshToken != null && refreshToken.isNotEmpty) {
      this.refreshToken = refreshToken;
    }
  }

  @override
  Future<void> saveSession({
    required String accessToken,
    String? refreshToken,
    required UserSummary user,
  }) async {
    await saveTokens(accessToken: accessToken, refreshToken: refreshToken);
    this.user = user;
  }

  @override
  Future<void> clear() async {
    cleared = true;
    accessToken = null;
    refreshToken = null;
    user = null;
  }
}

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

ResponseBody _jsonResponse(
  Map<String, dynamic> body, {
  int statusCode = 200,
  Map<String, List<String>>? headers,
}) {
  return ResponseBody.fromString(
    jsonEncode(body),
    statusCode,
    headers: {
      Headers.contentTypeHeader: [Headers.jsonContentType],
      ...?headers,
    },
  );
}

void main() {
  const demoUser = UserSummary(
    id: 'u-1',
    email: 'student1@demo.local',
    fullName: 'Học viên 1',
    role: UserRole.student,
    timezone: 'Asia/Ho_Chi_Minh',
  );

  group('extractRefreshCookie', () {
    test('trích xuất refresh_token không phân biệt hoa thường header', () {
      final headers = Headers.fromMap({
        'Set-Cookie': ['refresh_token=rt-abc-123; Path=/api/v1/auth; HttpOnly; Secure'],
      });
      expect(extractRefreshCookie(headers), 'rt-abc-123');
    });

    test('trả null khi không có refresh_token hoặc rỗng', () {
      expect(extractRefreshCookie(Headers()), isNull);
      expect(
        extractRefreshCookie(
          Headers.fromMap({
            'set-cookie': ['refresh_token=; Path=/api/v1/auth'],
          }),
        ),
        isNull,
      );
    });
  });

  group('AuthInterceptor single-flight refresh', () {
    test('3 request 401 TOKEN_EXPIRED song song chỉ refresh đúng 1 lần', () async {
      final storage = _FakeTokenStorage(
        accessToken: 'old-access',
        refreshToken: 'old-refresh',
        user: demoUser,
      );

      var refreshCount = 0;
      final refreshDio = Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'));
      refreshDio.httpClientAdapter = _MockAdapter((options) async {
        refreshCount++;
        expect(options.headers['Cookie'], 'refresh_token=old-refresh');
        await Future<void>.delayed(const Duration(milliseconds: 30));
        return _jsonResponse(
          {'accessToken': 'new-access'},
          headers: {
            'set-cookie': [
              'refresh_token=new-refresh; Path=/api/v1/auth; HttpOnly; Secure',
            ],
          },
        );
      });

      final dio = Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'));
      dio.httpClientAdapter = _MockAdapter((options) async {
        final auth = options.headers['Authorization'];
        if (auth == 'Bearer new-access') {
          return _jsonResponse({'ok': true, 'path': options.path});
        }
        return _jsonResponse(
          {'code': 'TOKEN_EXPIRED', 'detail': 'Token expired'},
          statusCode: 401,
        );
      });

      var expiredCalled = 0;
      dio.interceptors.add(
        AuthInterceptor(
          dio: dio,
          storage: storage,
          refreshDio: refreshDio,
          onSessionExpired: () => expiredCalled++,
        ),
      );

      final responses = await Future.wait([
        dio.get<Map<String, dynamic>>('/sessions'),
        dio.get<Map<String, dynamic>>('/notifications'),
        dio.get<Map<String, dynamic>>('/me'),
      ]);

      expect(refreshCount, 1);
      expect(expiredCalled, 0);
      expect(storage.cleared, isFalse);
      expect(storage.accessToken, 'new-access');
      expect(storage.refreshToken, 'new-refresh');
      for (final res in responses) {
        expect(res.statusCode, 200);
        expect(res.data?['ok'], isTrue);
      }
    });

    test('401 UNAUTHENTICATED cũng refresh và thử lại 1 lần', () async {
      final storage = _FakeTokenStorage(
        accessToken: 'expired-access',
        refreshToken: 'valid-refresh',
        user: demoUser,
      );

      var refreshCount = 0;
      final refreshDio = Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'));
      refreshDio.httpClientAdapter = _MockAdapter((_) async {
        refreshCount++;
        return _jsonResponse({'accessToken': 'fresh-access'});
      });

      final dio = Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'));
      dio.httpClientAdapter = _MockAdapter((options) async {
        if (options.headers['Authorization'] == 'Bearer fresh-access') {
          return _jsonResponse({'ok': true});
        }
        return _jsonResponse(
          {'code': 'UNAUTHENTICATED', 'detail': 'Unauthorized'},
          statusCode: 401,
        );
      });
      dio.interceptors.add(
        AuthInterceptor(dio: dio, storage: storage, refreshDio: refreshDio),
      );

      final res = await dio.get<Map<String, dynamic>>('/me');
      expect(refreshCount, 1);
      expect(res.statusCode, 200);
      expect(res.data?['ok'], isTrue);
    });

    test('lỗi mạng khi refresh KHÔNG xóa TokenStorage và KHÔNG báo hết phiên', () async {
      final storage = _FakeTokenStorage(
        accessToken: 'old-access',
        refreshToken: 'old-refresh',
        user: demoUser,
      );

      final refreshDio = Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'));
      refreshDio.httpClientAdapter = _MockAdapter((options) async {
        throw DioException.connectionError(
          requestOptions: options,
          reason: 'No internet',
        );
      });

      final dio = Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'));
      dio.httpClientAdapter = _MockAdapter(
        (_) async => _jsonResponse(
          {'code': 'TOKEN_EXPIRED', 'detail': 'Token expired'},
          statusCode: 401,
        ),
      );

      var expiredCalled = 0;
      dio.interceptors.add(
        AuthInterceptor(
          dio: dio,
          storage: storage,
          refreshDio: refreshDio,
          onSessionExpired: () => expiredCalled++,
        ),
      );

      await expectLater(
        () => dio.get<Map<String, dynamic>>('/me'),
        throwsA(
          isA<DioException>().having(
            (e) => e.error,
            'error',
            isA<ApiError>().having((a) => a.code, 'code', 'TOKEN_EXPIRED'),
          ),
        ),
      );

      expect(storage.cleared, isFalse);
      expect(storage.accessToken, 'old-access');
      expect(storage.refreshToken, 'old-refresh');
      expect(expiredCalled, 0);
    });

    test('refresh trả 401 thì xóa TokenStorage và gọi onSessionExpired', () async {
      final storage = _FakeTokenStorage(
        accessToken: 'old-access',
        refreshToken: 'revoked-refresh',
        user: demoUser,
      );

      final refreshDio = Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'));
      refreshDio.httpClientAdapter = _MockAdapter(
        (_) async => _jsonResponse(
          {'code': 'UNAUTHENTICATED', 'detail': 'Refresh revoked'},
          statusCode: 401,
        ),
      );

      final dio = Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'));
      dio.httpClientAdapter = _MockAdapter(
        (_) async => _jsonResponse(
          {'code': 'TOKEN_EXPIRED', 'detail': 'Token expired'},
          statusCode: 401,
        ),
      );

      var expiredCalled = 0;
      dio.interceptors.add(
        AuthInterceptor(
          dio: dio,
          storage: storage,
          refreshDio: refreshDio,
          onSessionExpired: () => expiredCalled++,
        ),
      );

      await expectLater(
        () => dio.get<Map<String, dynamic>>('/sessions'),
        throwsA(isA<DioException>()),
      );

      expect(storage.cleared, isTrue);
      expect(storage.accessToken, isNull);
      expect(storage.refreshToken, isNull);
      expect(expiredCalled, 1);
    });

    test('403 CONSENT_REQUIRED gọi onConsentRequired mà không xóa phiên', () async {
      final storage = _FakeTokenStorage(
        accessToken: 'valid-access',
        refreshToken: 'valid-refresh',
        user: demoUser,
      );

      final dio = Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'));
      dio.httpClientAdapter = _MockAdapter(
        (_) async => _jsonResponse(
          {'code': 'CONSENT_REQUIRED', 'detail': 'Consent required'},
          statusCode: 403,
        ),
      );

      var consentCalled = 0;
      dio.interceptors.add(
        AuthInterceptor(
          dio: dio,
          storage: storage,
          onConsentRequired: () => consentCalled++,
        ),
      );

      await expectLater(
        () => dio.get<Map<String, dynamic>>('/sessions'),
        throwsA(
          isA<DioException>().having(
            (e) => e.error,
            'error',
            isA<ApiError>().having((a) => a.code, 'code', 'CONSENT_REQUIRED'),
          ),
        ),
      );

      expect(consentCalled, 1);
      expect(storage.cleared, isFalse);
    });

    test('createRefreshDio kế thừa baseUrl và đầy đủ timeout từ dio gốc', () {
      final dio = Dio(
        BaseOptions(
          baseUrl: 'http://test.local/api/v1',
          connectTimeout: const Duration(seconds: 15),
          receiveTimeout: const Duration(seconds: 20),
          sendTimeout: const Duration(seconds: 10),
        ),
      );
      final interceptor = AuthInterceptor(
        dio: dio,
        storage: _FakeTokenStorage(),
      );

      final client = interceptor.createRefreshDio();
      addTearDown(client.close);

      expect(client.options.baseUrl, 'http://test.local/api/v1');
      expect(client.options.connectTimeout, const Duration(seconds: 15));
      expect(client.options.receiveTimeout, const Duration(seconds: 20));
      expect(client.options.sendTimeout, const Duration(seconds: 10));
      expect(client.options.headers['Accept'], 'application/json');
    });
  });
}
