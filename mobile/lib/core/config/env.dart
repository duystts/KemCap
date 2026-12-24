import 'dart:io' show Platform;
import 'package:flutter/foundation.dart' show kIsWeb;

/// Cấu hình môi trường cho ứng dụng KemCap Mobile.
///
/// Truyền `--dart-define=API_BASE_URL=http://<ip>:8080/api/v1` khi chạy trên
/// thiết bị thật hoặc môi trường production.
class Env {
  Env._();

  static const String _definedApiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
  );

  static const String _definedWebBaseUrl = String.fromEnvironment(
    'WEB_BASE_URL',
  );

  static String get apiBaseUrl {
    if (_definedApiBaseUrl.isNotEmpty) {
      return _definedApiBaseUrl;
    }
    if (!kIsWeb && Platform.isAndroid) {
      // Android Emulator ánh xạ 10.0.2.2 tới localhost của máy host.
      return 'http://10.0.2.2:8080/api/v1';
    }
    return 'http://localhost:8080/api/v1';
  }

  /// URL gốc của Web app để mở phòng học LiveKit nhúng trên trình duyệt.
  static String get webBaseUrl {
    if (_definedWebBaseUrl.isNotEmpty) {
      return _definedWebBaseUrl.replaceAll(RegExp(r'/+$'), '');
    }
    final normalizedApi = apiBaseUrl.replaceAll(RegExp(r'/+$'), '');
    if (normalizedApi.endsWith('/api/v1')) {
      return normalizedApi.substring(
        0,
        normalizedApi.length - '/api/v1'.length,
      );
    }
    return normalizedApi;
  }

  static String classroomWebUrl(String sessionId) =>
      '$webBaseUrl/sessions/$sessionId/classroom';
}
