import 'dart:async';
import 'dart:math' as math;

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../auth/providers/auth_provider.dart';
import '../data/notification_repository.dart';
import '../models/notification_dto.dart';

typedef NotificationsState = ({NotificationPageResponse page, bool unreadOnly});

final notificationsProvider =
    AsyncNotifierProvider<NotificationsNotifier, NotificationsState>(
      NotificationsNotifier.new,
    );

/// Số thông báo chưa đọc cho badge ở thanh điều hướng.
final unreadCountProvider = Provider<int>(
  (ref) => ref.watch(notificationsProvider).asData?.value.page.unreadCount ?? 0,
);

const Duration kNotificationPollInterval = Duration(seconds: 60);

class NotificationsNotifier extends AsyncNotifier<NotificationsState> {
  bool _unreadOnly = false;

  @override
  Future<NotificationsState> build() async {
    final canFetch = ref.watch(
      authProvider.select((s) => s.isAuthenticated && !s.isConsentRequired),
    );
    // Theo dõi user để tải lại khi đổi tài khoản.
    ref.watch(authProvider.select((s) => s.user?.id));
    if (!canFetch) {
      // Chưa đăng nhập / chưa đồng ý chính sách: không gọi API, không polling.
      return (page: _emptyPage(), unreadOnly: _unreadOnly);
    }
    final timer = Timer.periodic(kNotificationPollInterval, (_) => _poll());
    ref.onDispose(timer.cancel);
    return _load(_unreadOnly);
  }

  Future<NotificationsState> _load(bool unreadOnly) async {
    final page = await ref
        .read(notificationRepositoryProvider)
        .fetch(unreadOnly: unreadOnly);
    return (page: page, unreadOnly: unreadOnly);
  }

  /// Bỏ kết quả nếu người dùng đã đổi bộ lọc trong lúc chờ API.
  Future<void> refresh() async {
    final filter = _unreadOnly;
    final next = await AsyncValue.guard(() => _load(filter));
    if (filter == _unreadOnly) state = next;
  }

  Future<void> setUnreadOnly(bool value) async {
    _unreadOnly = value;
    state = const AsyncLoading();
    await refresh();
  }

  /// Polling nền: lỗi mạng thoáng qua thì giữ nguyên danh sách và badge hiện tại.
  Future<void> _poll() async {
    if (state.isLoading) return;
    final filter = _unreadOnly;
    try {
      final next = await _load(filter);
      if (filter == _unreadOnly) state = AsyncData(next);
    } catch (_) {}
  }

  Future<void> markRead(String id) async {
    final current = state.asData?.value;
    if (current != null &&
        current.page.items.any((e) => e.id == id && e.isUnread)) {
      final p = current.page;
      final now = DateTime.now().toUtc();
      final items = [
        for (final e in p.items)
          if (e.id != id)
            e
          else if (!current.unreadOnly)
            e.copyWith(readAt: now),
      ];
      state = AsyncData((
        unreadOnly: current.unreadOnly,
        page: NotificationPageResponse(
          items: items,
          totalElements: p.totalElements,
          totalPages: p.totalPages,
          page: p.page,
          size: p.size,
          unreadCount: math.max(0, p.unreadCount - 1),
        ),
      ));
    }
    try {
      await ref.read(notificationRepositoryProvider).markRead(id);
    } catch (_) {
      await refresh();
      rethrow;
    }
  }

  Future<void> markAllRead() async {
    await ref.read(notificationRepositoryProvider).markAllRead();
    await refresh();
  }

  static NotificationPageResponse _emptyPage() => NotificationPageResponse(
    items: const [],
    totalElements: 0,
    totalPages: 0,
    page: 0,
    size: 20,
    unreadCount: 0,
  );
}
