import 'dart:async';
import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../features/auth/providers/auth_provider.dart';
import '../config/env.dart';
import '../storage/token_storage.dart';
import 'api_error.dart';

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

  dio.interceptors.add(
    AuthInterceptor(
      dio: dio,
      storage: storage,
      onSessionExpired: () =>
          ref.read(authProvider.notifier).handleSessionExpired(),
      onConsentRequired: () =>
          ref.read(authProvider.notifier).markConsentRequired(),
    ),
  );
  return dio;
});

/// Trích xuất giá trị `refresh_token` từ danh sách header `Set-Cookie`.
///
/// Backend đặt cờ `Secure` trên cookie `refresh_token`; khi phát triển local
/// qua HTTP (vd: `http://10.0.2.2:8080`), cookie jar tiêu chuẩn sẽ bỏ qua
/// cookie này. Đọc và gửi thủ công qua `TokenStorage` giúp luồng refresh hoạt
/// động nhất quán cả ở local HTTP lẫn HTTPS production.
String? extractRefreshCookie(Headers headers) {
  List<String>? cookies;
  for (final entry in headers.map.entries) {
    if (entry.key.toLowerCase() == 'set-cookie') {
      cookies = entry.value;
      break;
    }
  }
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

class _RefreshResult {
  const _RefreshResult({this.accessToken, this.revoked = false});

  final String? accessToken;
  final bool revoked;
}

/// Interceptor tự động gắn Bearer token và thực hiện refresh single-flight
/// (queued) bằng [Completer] khi gặp 401 `TOKEN_EXPIRED` hoặc `UNAUTHENTICATED`.
class AuthInterceptor extends Interceptor {
  AuthInterceptor({
    required this.dio,
    required this.storage,
    this.refreshDio,
    this.onSessionExpired,
    this.onConsentRequired,
  });

  final Dio dio;
  final TokenStorage storage;
  final Dio? refreshDio;
  final VoidCallback? onSessionExpired;
  final VoidCallback? onConsentRequired;

  Completer<_RefreshResult>? _refreshCompleter;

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
    final errorCode = data is Map ? data['code']?.toString() : null;
    final alreadyRetried = err.requestOptions.extra['_retried'] == true;
    final isAuthPath = err.requestOptions.path.startsWith('/auth/');

    final shouldRefresh =
        statusCode == 401 &&
        (errorCode == 'TOKEN_EXPIRED' || errorCode == 'UNAUTHENTICATED') &&
        !alreadyRetried &&
        !isAuthPath;

    if (shouldRefresh) {
      final result = await _performSingleFlightRefresh();
      final newAccess = result.accessToken;
      if (newAccess != null && newAccess.isNotEmpty) {
        final retryOptions = err.requestOptions;
        retryOptions.extra['_retried'] = true;
        retryOptions.headers['Authorization'] = 'Bearer $newAccess';
        try {
          final retryRes = await dio.fetch<dynamic>(retryOptions);
          return handler.resolve(retryRes);
        } on DioException catch (retryErr) {
          return handler.next(
            retryErr.copyWith(error: ApiError.fromDioException(retryErr)),
          );
        }
      }
    }

    if (statusCode == 403 && errorCode == 'CONSENT_REQUIRED') {
      onConsentRequired?.call();
    }

    handler.next(err.copyWith(error: ApiError.fromDioException(err)));
  }

  @visibleForTesting
  Dio createRefreshDio() {
    return Dio(
      BaseOptions(
        baseUrl: dio.options.baseUrl,
        connectTimeout: dio.options.connectTimeout,
        receiveTimeout: dio.options.receiveTimeout,
        sendTimeout: dio.options.sendTimeout,
        headers: const {'Accept': 'application/json'},
      ),
    );
  }

  Future<_RefreshResult> _performSingleFlightRefresh() async {
    final existing = _refreshCompleter;
    if (existing != null) {
      return existing.future;
    }

    final completer = Completer<_RefreshResult>();
    _refreshCompleter = completer;

    try {
      final refreshToken = await storage.readRefreshToken();
      if (refreshToken == null || refreshToken.isEmpty) {
        await storage.clear();
        onSessionExpired?.call();
        final result = const _RefreshResult(revoked: true);
        completer.complete(result);
        return result;
      }

      final ownsClient = refreshDio == null;
      final client = refreshDio ?? createRefreshDio();
      late final Response<Map<String, dynamic>> refreshRes;
      try {
        refreshRes = await client.post<Map<String, dynamic>>(
          '/auth/refresh',
          options: Options(headers: {'Cookie': 'refresh_token=$refreshToken'}),
        );
      } finally {
        if (ownsClient) {
          client.close();
        }
      }

      final body = refreshRes.data;
      final newAccess = body?['accessToken'] as String?;
      final newRefresh = extractRefreshCookie(refreshRes.headers);

      if (newAccess != null && newAccess.isNotEmpty) {
        await storage.saveTokens(
          accessToken: newAccess,
          refreshToken: newRefresh ?? refreshToken,
        );
        final result = _RefreshResult(accessToken: newAccess);
        completer.complete(result);
        return result;
      }

      // Phản hồi 2xx nhưng thiếu accessToken -> coi như phiên không hợp lệ.
      await storage.clear();
      onSessionExpired?.call();
      final result = const _RefreshResult(revoked: true);
      completer.complete(result);
      return result;
    } on DioException catch (e) {
      final status = e.response?.statusCode;
      // Chỉ xóa phiên khi máy chủ từ chối (4xx); lỗi mạng hoặc 5xx giữ nguyên token.
      final isRevoked = status != null && status >= 400 && status < 500;
      if (isRevoked) {
        await storage.clear();
        onSessionExpired?.call();
      }
      final result = _RefreshResult(revoked: isRevoked);
      completer.complete(result);
      return result;
    } catch (_) {
      final result = const _RefreshResult();
      completer.complete(result);
      return result;
    } finally {
      _refreshCompleter = null;
    }
  }
}
