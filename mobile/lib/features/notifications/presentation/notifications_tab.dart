import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../../core/network/api_error.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../auth/models/user_summary.dart';
import '../../auth/providers/auth_provider.dart';
import '../../learning/providers/learning_providers.dart';
import '../../profile/presentation/profile_tab.dart';
import '../../scheduling/providers/student_home_provider.dart';
import '../../scheduling/providers/student_schedule_provider.dart';
import '../../scheduling/providers/teacher_schedule_provider.dart';
import '../models/notification_dto.dart';
import '../providers/notifications_provider.dart';

/// Backend gửi link theo Web FE; ánh xạ `/student/<mục>` sang tab đang có trên mobile.
const Map<String, String> _studentTabs = {
  'home': '/student/home',
  'schedule': '/student/schedule',
  'book': '/student/schedule',
  'learning-path': '/student/learning-path',
  'progress': '/student/learning-path',
  'assignments': '/student/learning-path',
  'packages': '/student/profile',
  'profile': '/student/profile',
  'notifications': '/student/notifications',
};

const Map<String, String> _teacherTabs = {
  'schedule': '/teacher/schedule',
  'availability': '/teacher/availability',
  'students': '/teacher/students',
  'profile': '/teacher/profile',
  'notifications': '/teacher/notifications',
};

/// Trả route mobile tương ứng, hoặc `null` nếu mobile chưa có màn hình cho link này.
String? resolveNotificationLink(String? link, UserRole role, {String? type}) {
  final (prefix, tabs) = switch (role) {
    UserRole.student => ('student', _studentTabs),
    UserRole.teacher => ('teacher', _teacherTabs),
    _ => (null, const <String, String>{}),
  };
  final segments = (Uri.tryParse(link ?? '')?.path ?? '')
      .split('/')
      .where((s) => s.isNotEmpty)
      .toList();
  if (prefix == null || segments.length < 2) return null;
  // `/sessions/{id}` dùng chung cho hai vai trò trên Web.
  if (segments.first == 'sessions') {
    return switch (type) {
      // Trên mobile, phiếu đánh giá nằm ở tab Lộ trình / Học viên.
      'REPORT_SUBMITTED' ||
      'REPORT_OVERDUE' => tabs['learning-path'] ?? tabs['students'],
      _ => tabs['schedule'],
    };
  }
  return segments.first == prefix ? tabs[segments[1]] : null;
}

class NotificationsTab extends ConsumerStatefulWidget {
  const NotificationsTab({super.key});

  @override
  ConsumerState<NotificationsTab> createState() => _NotificationsTabState();
}

class _NotificationsTabState extends ConsumerState<NotificationsTab> {
  final _scaffoldKey = GlobalKey<ScaffoldState>();
  bool _markingAll = false;

  /// Thông báo đang mở; bấm thông báo khác thì lần bấm sau cùng được ưu tiên.
  String? _openingId;

  String? get _userId => ref.read(authProvider).user?.id;

  Future<void> _markAllRead() async {
    if (_markingAll) return;
    setState(() => _markingAll = true);
    try {
      await _run(() => ref.read(notificationsProvider.notifier).markAllRead());
    } finally {
      if (mounted) setState(() => _markingAll = false);
    }
  }

  /// Chạy [action], báo lỗi qua SnackBar nếu màn hình còn mở và chưa đổi tài khoản.
  /// Trả `false` nếu lỗi.
  Future<bool> _run(Future<void> Function() action) async {
    final messenger = ScaffoldMessenger.maybeOf(context);
    // `context` nằm trên Scaffold của tab nên phải lấy qua key thay vì `Scaffold.maybeOf`.
    final scaffold = _scaffoldKey.currentState;
    final userId = _userId;
    try {
      await action();
      return true;
    } catch (e) {
      if (mounted &&
          userId == _userId &&
          messenger != null &&
          messenger.mounted &&
          scaffold != null &&
          scaffold.mounted) {
        messenger.showSnackBar(SnackBar(content: Text(apiErrorMessage(e))));
      }
      return false;
    }
  }

  /// Xử lý ở cấp tab: ô thông báo bị gỡ khỏi cây ngay khi đọc nếu đang lọc Chưa đọc.
  Future<void> _open(NotificationItem item) async {
    final user = ref.read(authProvider).user;
    if (user == null || _openingId == item.id) return;
    _openingId = item.id;
    try {
      final notifier = ref.read(notificationsProvider.notifier);
      // Thông báo đã đọc không cần `markRead`; tải lại danh sách để biết còn mạng.
      final online = await _run(
        () => item.isUnread ? notifier.markRead(item.id) : notifier.sync(),
      );
      final target = resolveNotificationLink(
        item.link,
        user.role,
        type: item.type,
      );
      bool isStale() => user.id != _userId || _openingId != item.id;
      // Đã bấm thông báo khác hoặc mobile chưa có màn hình đích thì dừng ở đây.
      if (!mounted || target == null || isStale()) return;
      // Mất mạng thì giữ dữ liệu đang có thay vì xóa để hiện màn lỗi.
      if (online) await _refreshData(user.role);
      if (!mounted || isStale()) return;
      final router = GoRouter.maybeOf(context);
      // Người dùng đã tự sang tab khác trong lúc chờ thì không kéo về.
      if (router != null && router.state.uri.path.endsWith('/notifications')) {
        router.go(target);
      }
    } finally {
      if (_openingId == item.id) _openingId = null;
    }
  }

  /// Thông báo nghĩa là dữ liệu trên server vừa đổi, còn các tab luôn sống trong
  /// `StatefulShellRoute` nên không tự tải lại (BUG-01). Một thông báo có thể ảnh
  /// hưởng nhiều tab nên làm mới tất cả; tab đang ẩn chỉ tải lại khi được mở.
  Future<void> _refreshData(UserRole role) async {
    if (role == UserRole.teacher) {
      ref.invalidate(teacherScheduleProvider);
      ref.invalidate(pendingSessionReportsProvider);
      ref.invalidate(teacherStudentsProvider);
      ref.invalidate(teacherAssignmentsProvider);
    } else {
      ref.invalidate(studentHomeProvider);
      ref.invalidate(studentScheduleProvider);
      ref.invalidate(availableSlotsProvider);
      ref.invalidate(activeLearningPathProvider);
      ref.invalidate(archivedLearningPathsProvider);
      ref.invalidate(studentProgressProvider);
      ref.invalidate(studentProficiencyProvider);
      ref.invalidate(studentAssignmentsProvider);
    }
    invalidateProfileTab(ref);
    // Gói có thể vừa được kích hoạt: cập nhật để router mở các tab của học viên.
    if (ref.read(authProvider).isProspect) {
      try {
        await ref.read(authProvider.notifier).reloadMe();
      } catch (_) {
        // Lỗi mạng: giữ trạng thái cũ, lần mở sau thử lại.
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(notificationsProvider);
    final unread = ref.watch(unreadCountProvider);
    final notifier = ref.read(notificationsProvider.notifier);
    final unreadOnly = state.asData?.value.unreadOnly ?? false;

    return Scaffold(
      key: _scaffoldKey,
      appBar: AppBar(
        title: const Text('Thông báo'),
        actions: [
          TextButton.icon(
            onPressed: unread == 0 || _markingAll ? null : _markAllRead,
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
                        physics: const AlwaysScrollableScrollPhysics(),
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
                        physics: const AlwaysScrollableScrollPhysics(),
                        itemCount: data.page.items.length,
                        separatorBuilder: (_, _) => const Divider(height: 1),
                        itemBuilder: (_, i) => _NotificationTile(
                          item: data.page.items[i],
                          onTap: () => _open(data.page.items[i]),
                        ),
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
  const _NotificationTile({required this.item, required this.onTap});

  final NotificationItem item;
  final VoidCallback onTap;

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
      onTap: onTap,
    );
  }
}
