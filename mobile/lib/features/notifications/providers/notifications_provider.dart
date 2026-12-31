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
      // Riverpod 3 mặc định tự thử lại khi build() lỗi; ở đây đã có nút Thử lại và polling.
      retry: (_, _) => null,
    );

/// Số thông báo chưa đọc cho badge ở thanh điều hướng.
final unreadCountProvider = Provider<int>(
  (ref) => ref.watch(notificationsProvider).asData?.value.page.unreadCount ?? 0,
);

const Duration kNotificationPollInterval = Duration(seconds: 60);

class NotificationsNotifier extends AsyncNotifier<NotificationsState> {
  bool _unreadOnly = false;
  String? _userId;

  /// Tăng mỗi lần `build()` chạy lại (đổi tài khoản, đăng xuất...).
  int _session = 0;

  /// Tăng mỗi lần có thao tác mới hơn; kết quả tải cũ hơn bị bỏ qua.
  int _requestId = 0;

  @override
  Future<NotificationsState> build() async {
    final canFetch = ref.watch(
      authProvider.select((s) => s.isAuthenticated && !s.isConsentRequired),
    );
    // Theo dõi user để tải lại khi đổi tài khoản.
    _userId = ref.watch(authProvider.select((s) => s.user?.id));
    _session++;
    _requestId++;
    _unreadOnly = false;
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

  bool _isSession(int session) =>
      ref.mounted &&
      session == _session &&
      ref.read(authProvider).user?.id == _userId;

  /// Kéo để tải lại hoặc bấm Thử lại; bỏ qua khi đang tải để chống bấm đúp.
  Future<void> refresh() async {
    if (state.isLoading) return;
    if (state.hasError) state = const AsyncLoading();
    await _reload();
  }

  Future<void> _reload() async {
    final session = _session;
    final requestId = ++_requestId;
    final next = await AsyncValue.guard(() => _load(_unreadOnly));
    if (_isSession(session) && requestId == _requestId) state = next;
  }

  Future<void> setUnreadOnly(bool value) async {
    _unreadOnly = value;
    state = const AsyncLoading();
    await _reload();
  }

  /// Polling nền: lỗi mạng thoáng qua thì giữ nguyên danh sách và badge hiện tại.
  Future<void> _poll() async {
    try {
      await sync();
    } catch (_) {}
  }

  /// Tải lại danh sách mà không xóa dữ liệu đang có; ném lỗi nếu tải thất bại.
  Future<void> sync() async {
    if (state.isLoading) return;
    final session = _session;
    final requestId = ++_requestId;
    final next = await _load(_unreadOnly);
    if (_isSession(session) && requestId == _requestId) {
      state = AsyncData(next);
    }
  }

  Future<void> markRead(String id) async {
    final session = _session;
    final current = state.asData?.value;
    if (current != null &&
        current.page.items.any((e) => e.id == id && e.isUnread)) {
      // Bỏ kết quả tải đang chờ vì nó chưa phản ánh lần đọc này.
      _requestId++;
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
      if (_isSession(session)) await _reload();
      rethrow;
    }
  }

  Future<void> markAllRead() async {
    final session = _session;
    await ref.read(notificationRepositoryProvider).markAllRead();
    if (_isSession(session)) await _reload();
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
