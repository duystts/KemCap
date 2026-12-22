import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../models/notification_dto.dart';

final notificationRepositoryProvider = Provider<NotificationRepository>(
  (ref) => NotificationRepository(ref.watch(dioProvider)),
);

class NotificationRepository {
  const NotificationRepository(this._dio);

  final Dio _dio;

  Future<NotificationPageResponse> fetch({
    bool unreadOnly = false,
    int page = 0,
    int size = 20,
  }) async {
    final res = await _dio.get<Object?>(
      '/notifications',
      queryParameters: {
        'page': page,
        'size': size,
        if (unreadOnly) 'unread': true,
      },
    );
    return NotificationPageResponse.parse(res.data);
  }

  Future<void> markRead(String id) =>
      _dio.post<void>('/notifications/$id/read');

  Future<void> markAllRead() => _dio.post<void>('/notifications/read-all');
}
