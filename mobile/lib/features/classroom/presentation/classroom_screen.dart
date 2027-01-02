import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import '../../../core/config/env.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../auth/models/user_summary.dart';
import '../../auth/providers/auth_provider.dart';
import '../../scheduling/models/scheduling_models.dart';
import '../models/join_info_dto.dart';
import '../providers/classroom_provider.dart';
import 'waiting_room_view.dart';

/// Màn hình vào phòng học trực tuyến (Phương án A — port `ClassroomPage.tsx`).
class ClassroomScreen extends ConsumerWidget {
  const ClassroomScreen({required this.sessionId, this.onBack, super.key});

  final String sessionId;
  final VoidCallback? onBack;

  void _handleBack(BuildContext context, bool isTeacher) {
    if (onBack != null) {
      onBack!();
      return;
    }
    final router = GoRouter.maybeOf(context);
    if (router != null) {
      if (router.canPop()) {
        router.pop();
      } else {
        router.go(isTeacher ? '/teacher/schedule' : '/student/schedule');
      }
      return;
    }
    Navigator.maybePop(context);
  }

  /// Nút "Quay lại lịch học" luôn mở tab lịch, kể cả khi vào lớp từ màn khác.
  void _goToSchedule(BuildContext context, bool isTeacher) {
    final router = GoRouter.maybeOf(context);
    if (onBack != null || router == null) {
      _handleBack(context, isTeacher);
      return;
    }
    router.go(isTeacher ? '/teacher/schedule' : '/student/schedule');
  }

  Future<void> _openUrl(
    BuildContext context,
    WidgetRef ref,
    String rawUrl, {
    bool requireHttps = false,
  }) async {
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = Scaffold.maybeOf(context);

    void showSnack(String msg) {
      if (messenger != null &&
          messenger.mounted &&
          scaffold != null &&
          scaffold.mounted) {
        messenger.showSnackBar(SnackBar(content: Text(msg)));
      }
    }

    final trimmed = rawUrl.trim();
    final uri = Uri.tryParse(trimmed);
    final scheme = uri?.scheme.toLowerCase();
    final isAllowedScheme = requireHttps
        ? scheme == 'https'
        : (scheme == 'https' || scheme == 'http');
    if (trimmed.isEmpty ||
        RegExp(r'\s').hasMatch(trimmed) ||
        uri == null ||
        !isAllowedScheme ||
        uri.host.isEmpty) {
      showSnack('Liên kết phòng học không hợp lệ.');
      return;
    }
    final launcher = ref.read(classroomUrlLauncherProvider);
    var launched = false;
    try {
      launched = await launcher(uri);
    } catch (_) {
      launched = false;
    }
    if (!launched) {
      showSnack('Không mở được trình duyệt. Vui lòng thử lại.');
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final user = ref.watch(authProvider.select((s) => s.user));
    final isTeacher = user?.role == UserRole.teacher;
    final timeZone = user?.timezone.isNotEmpty == true
        ? user!.timezone
        : DateTimeUtils.defaultTimeZone;
    final state = ref.watch(classroomProvider(sessionId));
    final notifier = ref.read(classroomProvider(sessionId).notifier);
    final clock = ref.watch(classroomClockProvider);

    return switch (state) {
      ClassroomLoading() => Scaffold(
        appBar: AppBar(
          title: const Text('Phòng học'),
          leading: IconButton(
            tooltip: 'Quay lại',
            icon: const Icon(Icons.arrow_back),
            onPressed: () => _handleBack(context, isTeacher),
          ),
        ),
        body: const Center(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              CircularProgressIndicator(),
              SizedBox(height: 16),
              Text('Đang chuẩn bị phòng học…'),
            ],
          ),
        ),
      ),
      ClassroomWaiting(:final session) => WaitingRoomView(
        startsAt: session.startsAt,
        timeZone: timeZone,
        nowProvider: clock,
        onOpen: notifier.refreshSilently,
        onBack: () => _handleBack(context, isTeacher),
        onGoToSchedule: () => _goToSchedule(context, isTeacher),
      ),
      ClassroomJoined(:final joinInfo, :final session) =>
        joinInfo.kind == JoinKind.external
            ? _ExternalClassroomView(
                joinInfo: joinInfo,
                session: session,
                timeZone: timeZone,
                onOpenRoom: (scaffoldContext) => _openUrl(
                  scaffoldContext,
                  ref,
                  joinInfo.url ?? '',
                  requireHttps: true,
                ),
                onBack: () => _handleBack(context, isTeacher),
                onGoToSchedule: () => _goToSchedule(context, isTeacher),
              )
            : _EmbeddedPreJoinView(
                sessionId: sessionId,
                joinInfo: joinInfo,
                session: session,
                timeZone: timeZone,
                onOpenWeb: (scaffoldContext) => _openUrl(
                  scaffoldContext,
                  ref,
                  Env.classroomWebUrl(sessionId),
                ),
                onRefreshAttendance: notifier.refreshAttendance,
                onBack: () => _handleBack(context, isTeacher),
                onGoToSchedule: () => _goToSchedule(context, isTeacher),
              ),
      ClassroomError(:final error) => Scaffold(
        appBar: AppBar(
          title: const Text('Phòng học'),
          leading: IconButton(
            tooltip: 'Quay lại',
            icon: const Icon(Icons.arrow_back),
            onPressed: () => _handleBack(context, isTeacher),
          ),
        ),
        body: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.videocam_off_outlined,
                    size: 56,
                    color: Theme.of(context).colorScheme.error,
                  ),
                  const SizedBox(height: 16),
                  Text(
                    'Không vào được phòng học',
                    textAlign: TextAlign.center,
                    style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    error.displayMessage,
                    textAlign: TextAlign.center,
                    style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                      color: Theme.of(context).colorScheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 24),
                  Wrap(
                    alignment: WrapAlignment.center,
                    spacing: 12,
                    runSpacing: 8,
                    children: [
                      FilledButton.icon(
                        key: const ValueKey('classroom_retry_button'),
                        onPressed: notifier.retry,
                        icon: const Icon(Icons.refresh),
                        label: const Text('Thử lại'),
                      ),
                      OutlinedButton.icon(
                        onPressed: () => _goToSchedule(context, isTeacher),
                        icon: const Icon(Icons.arrow_back),
                        label: const Text('Quay lại lịch học'),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    };
  }
}

class _ExternalClassroomView extends StatelessWidget {
  const _ExternalClassroomView({
    required this.joinInfo,
    required this.session,
    required this.timeZone,
    required this.onOpenRoom,
    required this.onBack,
    required this.onGoToSchedule,
  });

  final JoinInfoDto joinInfo;
  final SessionDto? session;
  final String timeZone;
  final void Function(BuildContext scaffoldContext) onOpenRoom;
  final VoidCallback onBack;
  final VoidCallback onGoToSchedule;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final isSafe = joinInfo.hasSafeExternalUrl;

    return Scaffold(
      appBar: AppBar(
        title: const Text('Lớp học trực tuyến 1-1'),
        leading: IconButton(
          tooltip: 'Quay lại',
          icon: const Icon(Icons.arrow_back),
          onPressed: onBack,
        ),
      ),
      body: Builder(
        builder: (scaffoldContext) => Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Icon(
                    Icons.open_in_new_rounded,
                    size: 56,
                    color: theme.colorScheme.primary,
                  ),
                  const SizedBox(height: 16),
                  Text(
                    'Lớp học trực tuyến 1-1',
                    textAlign: TextAlign.center,
                    style: theme.textTheme.headlineSmall?.copyWith(
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Buổi học diễn ra trên phòng họp của giáo viên. '
                    'Bấm nút dưới đây để mở phòng học.',
                    textAlign: TextAlign.center,
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                  if (session != null) ...[
                    const SizedBox(height: 16),
                    Card(
                      child: Padding(
                        padding: const EdgeInsets.all(14),
                        child: Row(
                          children: [
                            Icon(
                              Icons.schedule,
                              color: theme.colorScheme.primary,
                            ),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Text(
                                '${DateTimeUtils.formatDateTime(session!.startsAt, timeZone: timeZone)}'
                                ' – ${DateTimeUtils.formatTime(session!.endsAt, timeZone: timeZone)}',
                                style: theme.textTheme.bodyMedium?.copyWith(
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ],
                  if (!isSafe) ...[
                    const SizedBox(height: 16),
                    Card(
                      color: theme.colorScheme.errorContainer,
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Text(
                          'Liên kết phòng họp không sử dụng HTTPS nên không thể mở để đảm bảo an toàn.',
                          style: theme.textTheme.bodyMedium?.copyWith(
                            color: theme.colorScheme.onErrorContainer,
                          ),
                        ),
                      ),
                    ),
                  ],
                  const SizedBox(height: 24),
                  FilledButton.icon(
                    key: const ValueKey('open_external_room_button'),
                    onPressed: isSafe
                        ? () => onOpenRoom(scaffoldContext)
                        : null,
                    icon: const Icon(Icons.videocam_outlined),
                    label: const Text('Mở phòng học'),
                  ),
                  const SizedBox(height: 8),
                  OutlinedButton.icon(
                    onPressed: onGoToSchedule,
                    icon: const Icon(Icons.arrow_back),
                    label: const Text('Quay lại lịch học'),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _EmbeddedPreJoinView extends StatelessWidget {
  const _EmbeddedPreJoinView({
    required this.sessionId,
    required this.joinInfo,
    required this.session,
    required this.timeZone,
    required this.onOpenWeb,
    required this.onRefreshAttendance,
    required this.onBack,
    required this.onGoToSchedule,
  });

  final String sessionId;
  final JoinInfoDto joinInfo;
  final SessionDto? session;
  final String timeZone;
  final void Function(BuildContext scaffoldContext) onOpenWeb;
  final VoidCallback onRefreshAttendance;
  final VoidCallback onBack;
  final VoidCallback onGoToSchedule;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final studentJoinedAt = session?.studentJoinedAt;
    final teacherJoinedAt = session?.teacherJoinedAt;

    return Scaffold(
      appBar: AppBar(
        title: const Text('Lớp học trực tuyến 1-1'),
        leading: IconButton(
          tooltip: 'Quay lại',
          icon: const Icon(Icons.arrow_back),
          onPressed: onBack,
        ),
      ),
      body: Builder(
        builder: (scaffoldContext) => Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 440),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Icon(
                    Icons.video_camera_front_rounded,
                    size: 56,
                    color: theme.colorScheme.primary,
                  ),
                  const SizedBox(height: 16),
                  Text(
                    'Phòng học LiveKit đã sẵn sàng',
                    textAlign: TextAlign.center,
                    style: theme.textTheme.headlineSmall?.copyWith(
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    'Phòng: ${joinInfo.roomName ?? sessionId}',
                    textAlign: TextAlign.center,
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                  if (session != null) ...[
                    const SizedBox(height: 8),
                    Text(
                      '${DateTimeUtils.formatDateTime(session!.startsAt, timeZone: timeZone)}'
                      ' – ${DateTimeUtils.formatTime(session!.endsAt, timeZone: timeZone)}',
                      textAlign: TextAlign.center,
                      style: theme.textTheme.bodyMedium?.copyWith(
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                  const SizedBox(height: 20),
                  Card(
                    child: Padding(
                      padding: const EdgeInsets.all(16),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Trạng thái điểm danh',
                            style: theme.textTheme.titleMedium?.copyWith(
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          const SizedBox(height: 12),
                          _AttendanceRow(
                            label: 'Học viên',
                            joinedAt: studentJoinedAt,
                            timeZone: timeZone,
                          ),
                          const Divider(height: 20),
                          _AttendanceRow(
                            label: 'Giáo viên',
                            joinedAt: teacherJoinedAt,
                            timeZone: timeZone,
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Phòng video nhúng hiện chạy trên trình duyệt web. '
                    'Bấm nút bên dưới để mở phòng học.',
                    textAlign: TextAlign.center,
                    style: theme.textTheme.bodySmall?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 20),
                  FilledButton.icon(
                    key: const ValueKey('open_embedded_web_button'),
                    onPressed: () => onOpenWeb(scaffoldContext),
                    icon: const Icon(Icons.open_in_browser),
                    label: const Text('Mở phòng học trên trình duyệt'),
                  ),
                  const SizedBox(height: 8),
                  OutlinedButton.icon(
                    key: const ValueKey('refresh_attendance_button'),
                    onPressed: onRefreshAttendance,
                    icon: const Icon(Icons.refresh),
                    label: const Text('Cập nhật điểm danh'),
                  ),
                  const SizedBox(height: 8),
                  TextButton.icon(
                    onPressed: onGoToSchedule,
                    icon: const Icon(Icons.arrow_back),
                    label: const Text('Quay lại lịch học'),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _AttendanceRow extends StatelessWidget {
  const _AttendanceRow({
    required this.label,
    required this.joinedAt,
    required this.timeZone,
  });

  final String label;
  final DateTime? joinedAt;
  final String timeZone;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final hasJoined = joinedAt != null;
    final statusText = hasJoined
        ? 'Đã vào lúc ${DateTimeUtils.formatDateTime(joinedAt!, timeZone: timeZone)}'
        : 'Chưa vào phòng';

    return Row(
      children: [
        Icon(
          hasJoined ? Icons.check_circle : Icons.radio_button_unchecked,
          size: 20,
          color: hasJoined
              ? const Color(0xFF15803D)
              : theme.colorScheme.onSurfaceVariant,
        ),
        const SizedBox(width: 10),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                label,
                style: theme.textTheme.bodyMedium?.copyWith(
                  fontWeight: FontWeight.w600,
                ),
              ),
              Text(
                statusText,
                style: theme.textTheme.bodySmall?.copyWith(
                  color: theme.colorScheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
