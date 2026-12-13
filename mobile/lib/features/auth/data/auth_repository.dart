import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/network/api_client.dart';
import '../../../core/storage/token_storage.dart';
import '../models/user_summary.dart';

final authRepositoryProvider = Provider<AuthRepository>((ref) {
  return AuthRepository(
    dio: ref.watch(dioProvider),
    storage: ref.watch(tokenStorageProvider),
  );
});

class AuthException implements Exception {
  const AuthException(this.message);
  final String message;

  @override
  String toString() => message;
}

class AuthRepository {
  AuthRepository({required this.dio, required this.storage});

  final Dio dio;
  final TokenStorage storage;

  Future<UserSummary> login({
    required String email,
    required String password,
  }) async {
    try {
      final res = await dio.post<Map<String, dynamic>>(
        '/auth/login',
        data: {'email': email.trim(), 'password': password},
      );
      final data = res.data;
      if (data == null || data['accessToken'] == null || data['user'] == null) {
        throw const AuthException('Phản hồi đăng nhập không hợp lệ.');
      }

      final accessToken = data['accessToken'] as String;
      final user = UserSummary.fromJson(data['user'] as Map<String, dynamic>);
      final refreshToken = extractRefreshCookie(res.headers);

      if (user.role != UserRole.student &&
          user.role != UserRole.teacher &&
          user.role != UserRole.prospect) {
        throw const AuthException(
          'Ứng dụng di động dành cho Học viên và Giáo viên. Vui lòng dùng bản Web cho tài khoản Giáo vụ.',
        );
      }

      await storage.saveSession(
        accessToken: accessToken,
        refreshToken: refreshToken,
        user: user,
      );
      return user;
    } on DioException catch (e) {
      final body = e.response?.data;
      if (body is Map<String, dynamic> && body['detail'] is String) {
        throw AuthException(body['detail'] as String);
      }
      if (e.type == DioExceptionType.connectionError ||
          e.type == DioExceptionType.connectionTimeout) {
        throw const AuthException(
          'Không thể kết nối máy chủ. Kiểm tra lại backend đang chạy và API_BASE_URL.',
        );
      }
      throw const AuthException('Đăng nhập thất bại. Vui lòng thử lại.');
    }
  }

  Future<UserSummary?> restoreSession() async {
    final token = await storage.readAccessToken();
    final user = await storage.readUser();
    if (token == null || token.isEmpty || user == null) {
      return null;
    }
    return user;
  }

  Future<void> logout() async {
    final refreshToken = await storage.readRefreshToken();
    try {
      await dio.post<void>(
        '/auth/logout',
        options: refreshToken != null
            ? Options(headers: {'Cookie': 'refresh_token=$refreshToken'})
            : null,
      );
    } catch (_) {
      // Vẫn xóa phiên cục bộ ngay cả khi mạng không khả dụng.
    } finally {
      await storage.clear();
    }
  }
}
