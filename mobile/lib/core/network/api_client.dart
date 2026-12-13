import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../config/env.dart';
import '../storage/token_storage.dart';

final dioProvider = Provider<Dio>((ref) {
  final storage = ref.watch(tokenStorageProvider);
  final dio = Dio(
    BaseOptions(
      baseUrl: Env.apiBaseUrl,
      connectTimeout: const Duration(seconds: 15),
      receiveTimeout: const Duration(seconds: 20),
      headers: const {'Accept': 'application/json'},
    ),
  );

  dio.interceptors.add(_AuthInterceptor(dio: dio, storage: storage));
  return dio;
});

/// Trích xuất giá trị `refresh_token` từ danh sách header `Set-Cookie`.
///
/// Backend đặt cờ `Secure` trên cookie `refresh_token`; khi phát triển local
/// qua HTTP (vd: `http://10.0.2.2:8080`), cookie jar tiêu chuẩn sẽ bỏ qua
/// cookie này. Đọc và gửi thủ công qua `TokenStorage` giúp luồng refresh hoạt
/// động nhất quán cả ở local HTTP lẫn HTTPS production.
String? extractRefreshCookie(Headers headers) {
  final cookies = headers.map['set-cookie'];
  if (cookies == null) return null;
  for (final raw in cookies) {
    final parts = raw.split(';');
    if (parts.isEmpty) continue;
    final kv = parts.first.trim();
    if (kv.startsWith('refresh_token=')) {
      final value = kv.substring('refresh_token='.length).trim();
      return value.isEmpty ? null : value;
    }
  }
  return null;
}

class _AuthInterceptor extends Interceptor {
  _AuthInterceptor({required this.dio, required this.storage});

  final Dio dio;
  final TokenStorage storage;
  bool _isRefreshing = false;

  @override
  Future<void> onRequest(
    RequestOptions options,
    RequestInterceptorHandler handler,
  ) async {
    final isAuthPath = options.path.startsWith('/auth/');
    if (!isAuthPath) {
      final token = await storage.readAccessToken();
      if (token != null && token.isNotEmpty) {
        options.headers['Authorization'] = 'Bearer $token';
      }
    }
    handler.next(options);
  }

  @override
  Future<void> onError(
    DioException err,
    ErrorInterceptorHandler handler,
  ) async {
    final statusCode = err.response?.statusCode;
    final data = err.response?.data;
    final errorCode = data is Map<String, dynamic> ? data['code'] : null;
    final alreadyRetried = err.requestOptions.extra['_retried'] == true;

    if (statusCode == 401 &&
        errorCode == 'TOKEN_EXPIRED' &&
        !alreadyRetried &&
        !_isRefreshing) {
      final refreshToken = await storage.readRefreshToken();
      if (refreshToken != null && refreshToken.isNotEmpty) {
        _isRefreshing = true;
        try {
          final refreshDio = Dio(BaseOptions(baseUrl: dio.options.baseUrl));
          final refreshRes = await refreshDio.post<Map<String, dynamic>>(
            '/auth/refresh',
            options: Options(
              headers: {'Cookie': 'refresh_token=$refreshToken'},
            ),
          );
          final body = refreshRes.data;
          final newAccess = body?['accessToken'] as String?;
          final newRefresh = extractRefreshCookie(refreshRes.headers);
          final existingUser = await storage.readUser();

          if (newAccess != null && existingUser != null) {
            await storage.saveSession(
              accessToken: newAccess,
              refreshToken: newRefresh ?? refreshToken,
              user: existingUser,
            );
            final retryOptions = err.requestOptions;
            retryOptions.extra['_retried'] = true;
            retryOptions.headers['Authorization'] = 'Bearer $newAccess';
            final retryRes = await dio.fetch<dynamic>(retryOptions);
            return handler.resolve(retryRes);
          }
        } catch (_) {
          await storage.clear();
        } finally {
          _isRefreshing = false;
        }
      }
    }
    handler.next(err);
  }
}
