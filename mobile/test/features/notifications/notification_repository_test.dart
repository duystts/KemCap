import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/notifications/data/notification_repository.dart';

void main() {
  final dio = Dio()
    ..interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, handler) => handler.reject(
          DioException.connectionError(
            requestOptions: options,
            reason: 'offline',
          ),
        ),
      ),
    );
  final repo = NotificationRepository(dio);

  for (final (name, call) in <(String, Future<Object?> Function())>[
    ('fetch', repo.fetch),
    ('markRead', () => repo.markRead('n1')),
    ('markAllRead', repo.markAllRead),
  ]) {
    test('$name đổi DioException thành ApiError', () {
      expect(
        call(),
        throwsA(isA<ApiError>().having((e) => e.code, 'code', 'NETWORK_ERROR')),
      );
    });
  }
}
