import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/network/api_client.dart';
import '../../../core/network/api_error.dart';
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
      final loginUser = UserSummary.fromJson(
        data['user'] as Map<String, dynamic>,
      );
      final refreshToken = extractRefreshCookie(res.headers);

      if (loginUser.role != UserRole.student &&
          loginUser.role != UserRole.teacher) {
        throw const AuthException(
          'Ứng dụng di động dành cho Học viên và Giáo viên. Vui lòng dùng bản Web cho tài khoản Giáo vụ.',
        );
      }

      await storage.saveSession(
        accessToken: accessToken,
        refreshToken: refreshToken,
        user: loginUser,
      );

      // Gọi GET /me để lấy consentRequired & currentPolicyVersion mới nhất.
      try {
        final me = await fetchMe();
        await storage.saveSession(
          accessToken: accessToken,
          refreshToken: refreshToken,
          user: me,
        );
        return me;
      } on DioException catch (e) {
        final apiErr = ApiError.fromDioException(e);
        if (apiErr.isNetworkError) {
          return loginUser;
        }
        if (apiErr.code == 'CONSENT_REQUIRED') {
          return loginUser.copyWith(consentRequired: true);
        }
        throw AuthException(apiErr.displayMessage);
      }
    } on DioException catch (e) {
      final apiErr = ApiError.fromDioException(e);
      if (apiErr.isNetworkError) {
        throw const AuthException(
          'Không thể kết nối máy chủ. Kiểm tra lại backend đang chạy và API_BASE_URL.',
        );
      }
      throw AuthException(apiErr.displayMessage);
    }
  }

  Future<UserSummary> fetchMe() async {
    final res = await dio.get<Map<String, dynamic>>('/me');
    final data = res.data;
    if (data == null) {
      throw const AuthException('Phản hồi thông tin tài khoản không hợp lệ.');
    }
    return UserSummary.fromJson(data);
  }

  Future<StudentStatus> fetchStudentStatus() async {
    final res = await dio.get<Map<String, dynamic>>('/me/student-status');
    final data = res.data;
    if (data == null) {
      return const StudentStatus(prospect: false);
    }
    return StudentStatus.fromJson(data);
  }

  Future<void> acceptPolicy(String policyVersion) async {
    await dio.post<void>(
      '/me/consents',
      data: {'policyVersion': policyVersion},
    );
  }

  Future<UserSummary?> restoreSession() async {
    final token = await storage.readAccessToken();
    final cachedUser = await storage.readUser();
    if (token == null || token.isEmpty || cachedUser == null) {
      return null;
    }
    try {
      final me = await fetchMe();
      await storage.saveSession(accessToken: token, user: me);
      return me;
    } on DioException catch (e) {
      final apiErr = ApiError.fromDioException(e);
      if (apiErr.isNetworkError) {
        return cachedUser;
      }
      if (apiErr.code == 'CONSENT_REQUIRED') {
        return cachedUser.copyWith(consentRequired: true);
      }
      return null;
    } catch (_) {
      return cachedUser;
    }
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
