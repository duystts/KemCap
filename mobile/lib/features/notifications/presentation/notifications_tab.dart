import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../../core/network/api_error.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../auth/providers/auth_provider.dart';
import '../models/notification_dto.dart';
import '../providers/notifications_provider.dart';

/// Chỉ điều hướng nội bộ tới `/student/...` hoặc `/teacher/...` (link tuyệt đối lấy phần path).
String? resolveNotificationLink(String? link) {
  if (link == null || link.isEmpty) return null;
  final path = link.startsWith('http')
      ? (Uri.tryParse(link)?.path ?? '')
      : link;
  return path.startsWith('/student/') || path.startsWith('/teacher/')
      ? path
      : null;
}

class NotificationsTab extends ConsumerWidget {
  const NotificationsTab({super.key});

  /// Giữ sẵn [ScaffoldMessengerState] vì ô thông báo có thể bị gỡ khỏi cây sau khi đọc.
  static Future<void> _run(
    ScaffoldMessengerState messenger,
    Future<void> Function() action,
  ) async {
    try {
      await action();
    } catch (e) {
      messenger.showSnackBar(SnackBar(content: Text(apiErrorMessage(e))));
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(notificationsProvider);
    final unread = ref.watch(unreadCountProvider);
    final notifier = ref.read(notificationsProvider.notifier);
    final unreadOnly = state.asData?.value.unreadOnly ?? false;

    return Scaffold(
      appBar: AppBar(
        title: const Text('Thông báo'),
        actions: [
          TextButton.icon(
            onPressed: unread == 0
                ? null
                : () =>
                      _run(ScaffoldMessenger.of(context), notifier.markAllRead),
            icon: const Icon(Icons.done_all, size: 18),
            label: const Text('Đọc tất cả'),
          ),
        ],
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.all(12),
            child: SizedBox(
              width: double.infinity,
              child: SegmentedButton<bool>(
                segments: const [
                  ButtonSegment(value: false, label: Text('Tất cả')),
                  ButtonSegment(value: true, label: Text('Chưa đọc')),
                ],
                selected: {unreadOnly},
                onSelectionChanged: (s) => notifier.setUnreadOnly(s.first),
              ),
            ),
          ),
          Expanded(
            child: state.when(
              loading: () => const Center(child: CircularProgressIndicator()),
              error: (e, _) => Center(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(apiErrorMessage(e)),
                    const SizedBox(height: 12),
                    FilledButton(
                      onPressed: notifier.refresh,
                      child: const Text('Thử lại'),
                    ),
                  ],
                ),
              ),
              data: (data) => RefreshIndicator(
                onRefresh: notifier.refresh,
                child: data.page.items.isEmpty
                    ? ListView(
                        children: [
                          const SizedBox(height: 120),
                          Center(
                            child: Text(
                              data.unreadOnly
                                  ? 'Không có thông báo chưa đọc.'
                                  : 'Không có thông báo nào.',
                            ),
                          ),
                        ],
                      )
                    : ListView.separated(
                        itemCount: data.page.items.length,
                        separatorBuilder: (_, _) => const Divider(height: 1),
                        itemBuilder: (_, i) =>
                            _NotificationTile(item: data.page.items[i]),
                      ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _NotificationTile extends ConsumerWidget {
  const _NotificationTile({required this.item});

  final NotificationItem item;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final cs = Theme.of(context).colorScheme;
    final timeZone =
        ref.watch(authProvider.select((s) => s.user?.timezone)) ??
        DateTimeUtils.defaultTimeZone;

    return ListTile(
      leading: Container(
        width: 10,
        height: 10,
        margin: const EdgeInsets.only(top: 6),
        decoration: BoxDecoration(
          color: item.isUnread ? cs.primary : Colors.transparent,
          shape: BoxShape.circle,
        ),
      ),
      title: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (item.typeLabel != null)
            Text(
              item.typeLabel!,
              style: TextStyle(fontSize: 11, color: cs.primary),
            ),
          Text(
            item.title,
            style: TextStyle(
              fontWeight: item.isUnread ? FontWeight.bold : FontWeight.normal,
            ),
          ),
        ],
      ),
      subtitle: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (item.body != null && item.body!.isNotEmpty) Text(item.body!),
          Text(
            DateTimeUtils.formatDateTime(item.createdAt, timeZone: timeZone),
            style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant),
          ),
        ],
      ),
      onTap: () async {
        final target = resolveNotificationLink(item.link);
        final router = GoRouter.of(context);
        final messenger = ScaffoldMessenger.of(context);
        if (item.isUnread) {
          await NotificationsTab._run(
            messenger,
            () => ref.read(notificationsProvider.notifier).markRead(item.id),
          );
        }
        if (target != null) router.go(target);
      },
    );
  }
}
