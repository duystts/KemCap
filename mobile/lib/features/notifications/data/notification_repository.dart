import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../../../core/network/api_error.dart';
import '../models/notification_dto.dart';

final notificationRepositoryProvider = Provider<NotificationRepository>(
  (ref) => NotificationRepository(ref.watch(dioProvider)),
);

class NotificationRepository {
  const NotificationRepository(this._dio);

  final Dio _dio;

  Future<T> _guard<T>(Future<T> Function() run) async {
    try {
      return await run();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<NotificationPageResponse> fetch({
    bool unreadOnly = false,
    int page = 0,
    int size = 20,
  }) => _guard(() async {
    final res = await _dio.get<Object?>(
      '/notifications',
      queryParameters: {
        'page': page,
        'size': size,
        if (unreadOnly) 'unread': true,
      },
    );
    return NotificationPageResponse.parse(res.data);
  });

  Future<void> markRead(String id) =>
      _guard(() => _dio.post<void>('/notifications/$id/read'));

  Future<void> markAllRead() =>
      _guard(() => _dio.post<void>('/notifications/read-all'));
}
