import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import '../../../core/network/api_error.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../../core/widgets/status_badge.dart';
import '../../auth/providers/auth_provider.dart';
import '../../profile/models/profile_models.dart';
import '../models/scheduling_models.dart';
import '../providers/student_home_provider.dart';
import 'widgets/session_feedback_card.dart';

class StudentHomeTab extends ConsumerWidget {
  const StudentHomeTab({
    this.onBookTap,
    this.onPackagesTap,
    this.onSessionTap,
    this.onNotificationsTap,
    this.onProfileTap,
    super.key,
  });

  final VoidCallback? onBookTap;
  final VoidCallback? onPackagesTap;
  final ValueChanged<SessionDto>? onSessionTap;
  final VoidCallback? onNotificationsTap;
  final VoidCallback? onProfileTap;

  static const _prospectEntries = [
    (
      icon: Icons.quiz_outlined,
      title: 'Làm test thử',
      description:
          'Bài test ngắn giúp biết trình độ hiện tại theo từng kỹ năng.',
    ),
    (
      icon: Icons.local_offer_outlined,
      title: 'Xem gói mở bán',
      description: 'Các gói học 1-1 đang nhận đăng ký, kèm số buổi và học phí.',
    ),
    (
      icon: Icons.support_agent_outlined,
      title: 'Yêu cầu tư vấn',
      description:
          'Để lại số điện thoại, trung tâm sẽ gọi lại tư vấn lộ trình phù hợp.',
    ),
  ];

  void _navigateOr(BuildContext context, VoidCallback? callback, String path) {
    if (callback != null) {
      callback();
      return;
    }
    GoRouter.maybeOf(context)?.go(path);
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final auth = ref.watch(authProvider);
    final timeZone = auth.user?.timezone ?? DateTimeUtils.defaultTimeZone;
    final homeAsync = ref.watch(studentHomeProvider);

    return Scaffold(
      appBar: AppBar(title: const Text('Trang chủ')),
      body: homeAsync.when(
        loading: () => const Center(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              CircularProgressIndicator(),
              SizedBox(height: 12),
              Text('Đang tải…'),
            ],
          ),
        ),
        error: (error, _) => _ErrorState(
          message: apiErrorMessage(error),
          onRetry: () => ref.read(studentHomeProvider.notifier).retry(),
        ),
        data: (data) => RefreshIndicator(
          onRefresh: () => ref.read(studentHomeProvider.notifier).refresh(),
          child: ListView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.all(16),
            children: data.isProspect
                ? _buildProspectContent(context, auth.user?.fullName, data)
                : _buildActiveStudentContent(context, ref, timeZone, data),
          ),
        ),
      ),
    );
  }

  List<Widget> _buildProspectContent(
    BuildContext context,
    String? fullName,
    StudentHomeData data,
  ) {
    final theme = Theme.of(context);
    final trimmedName = fullName?.trim() ?? '';
    final displayName = trimmedName.isNotEmpty ? trimmedName : 'bạn';
    final pendingPackage = data.studentStatus.pendingPackageName?.trim();

    return [
      Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Chào mừng $displayName',
                style: theme.textTheme.titleLarge,
              ),
              const SizedBox(height: 8),
              Text(
                'Tài khoản của bạn đã sẵn sàng. Bạn chưa có gói học đang hoạt động.',
                style: theme.textTheme.bodyMedium?.copyWith(
                  color: theme.colorScheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ),
      ),
      if (pendingPackage != null && pendingPackage.isNotEmpty) ...[
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const StatusBadge(status: 'PENDING_PAYMENT'),
                const SizedBox(height: 8),
                Text(
                  'Gói "$pendingPackage" của bạn đang chờ kích hoạt sau khi thanh toán.',
                  style: theme.textTheme.bodyMedium,
                ),
              ],
            ),
          ),
        ),
      ],
      const SizedBox(height: 12),
      Text(
        'Bắt đầu bằng một trong các bước dưới đây',
        style: theme.textTheme.titleMedium,
      ),
      const SizedBox(height: 8),
      for (final entry in _prospectEntries) ...[
        Card(
          child: ListTile(
            leading: Icon(entry.icon, color: theme.colorScheme.primary),
            title: Text(entry.title),
            subtitle: Text(entry.description),
          ),
        ),
        const SizedBox(height: 8),
      ],
      const SizedBox(height: 8),
      FilledButton.icon(
        onPressed: () =>
            _navigateOr(context, onNotificationsTap, '/student/notifications'),
        icon: const Icon(Icons.notifications_outlined),
        label: const Text('Xem thông báo'),
      ),
      const SizedBox(height: 8),
      OutlinedButton.icon(
        onPressed: () => _navigateOr(context, onProfileTap, '/student/profile'),
        icon: const Icon(Icons.person_outline),
        label: const Text('Mở hồ sơ cá nhân'),
      ),
    ];
  }

  List<Widget> _buildActiveStudentContent(
    BuildContext context,
    WidgetRef ref,
    String timeZone,
    StudentHomeData data,
  ) {
    final theme = Theme.of(context);
    return [
      _RemainingSessionsCard(
        data: data,
        onPackagesTap: () =>
            _navigateOr(context, onPackagesTap, '/student/profile'),
      ),
      if (data.assignedTeacher != null) ...[
        const SizedBox(height: 12),
        _AssignedTeacherCard(teacher: data.assignedTeacher!),
      ],
      const SizedBox(height: 12),
      _UpcomingSessionsCard(
        sessions: data.upcomingSessions,
        timeZone: timeZone,
        onBookTap: () => _navigateOr(context, onBookTap, '/student/schedule'),
        onSessionTap: (session) {
          if (onSessionTap != null) {
            onSessionTap!(session);
            return;
          }
          GoRouter.maybeOf(context)?.go('/student/schedule');
        },
      ),
      const SizedBox(height: 16),
      Text('Đánh giá buổi học', style: theme.textTheme.titleMedium),
      const SizedBox(height: 8),
      if (data.sessionsToRate.isEmpty)
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Text(
              'Không có buổi học nào cần đánh giá.',
              style: theme.textTheme.bodyMedium?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
          ),
        )
      else
        for (final session in data.sessionsToRate) ...[
          SessionFeedbackCard(
            key: ValueKey('feedback_card_${session.id}'),
            session: session,
            timeZone: timeZone,
            existingFeedback: data.submittedFeedbackBySessionId[session.id],
            onSubmit: (stars, comment) => ref
                .read(studentHomeProvider.notifier)
                .submitFeedback(
                  sessionId: session.id,
                  stars: stars,
                  comment: comment,
                )
                .then((_) {}),
          ),
          const SizedBox(height: 8),
        ],
    ];
  }
}

class _RemainingSessionsCard extends StatelessWidget {
  const _RemainingSessionsCard({
    required this.data,
    required this.onPackagesTap,
  });

  final StudentHomeData data;
  final VoidCallback onPackagesTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Text(
                    'Buổi còn lại',
                    style: theme.textTheme.titleMedium,
                  ),
                ),
                if (data.hasActiveEnrollment)
                  const StatusBadge(status: 'ACTIVE'),
              ],
            ),
            const SizedBox(height: 8),
            if (data.hasActiveEnrollment) ...[
              Text(
                '${data.sessionsRemaining}',
                style: theme.textTheme.headlineLarge?.copyWith(
                  fontWeight: FontWeight.w700,
                ),
              ),
              Text(
                '${data.activeEnrollmentCount} gói đang dùng',
                style: theme.textTheme.bodySmall?.copyWith(
                  color: theme.colorScheme.onSurfaceVariant,
                ),
              ),
            ] else
              Text(
                'Chưa có gói đang dùng.',
                style: theme.textTheme.bodyMedium?.copyWith(
                  color: theme.colorScheme.onSurfaceVariant,
                ),
              ),
            const SizedBox(height: 4),
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton(
                onPressed: onPackagesTap,
                child: const Text('Xem gói học'),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _AssignedTeacherCard extends StatelessWidget {
  const _AssignedTeacherCard({required this.teacher});

  final AssignedTeacherDto teacher;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final fullName = teacher.fullName.trim();
    final bio = teacher.bio?.trim();
    final specialties = teacher.specialties
        .map((s) => s.trim())
        .where((s) => s.isNotEmpty)
        .toList();
    return Card(
      key: const ValueKey('student_home_teacher_card'),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Semantics(
              header: true,
              child: Text(
                'Giáo viên phụ trách',
                style: theme.textTheme.titleMedium,
              ),
            ),
            if (fullName.isNotEmpty ||
                specialties.isNotEmpty ||
                (bio != null && bio.isNotEmpty)) ...[
              const SizedBox(height: 8),
              MergeSemantics(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    if (fullName.isNotEmpty)
                      Text(
                        fullName,
                        style: theme.textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    if (specialties.isNotEmpty) ...[
                      if (fullName.isNotEmpty) const SizedBox(height: 4),
                      Text(
                        'Chuyên môn: ${specialties.join(', ')}',
                        style: theme.textTheme.bodyMedium,
                      ),
                    ],
                    if (bio != null && bio.isNotEmpty) ...[
                      if (fullName.isNotEmpty || specialties.isNotEmpty)
                        const SizedBox(height: 4),
                      Text(
                        bio,
                        style: theme.textTheme.bodySmall?.copyWith(
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _UpcomingSessionsCard extends StatelessWidget {
  const _UpcomingSessionsCard({
    required this.sessions,
    required this.timeZone,
    required this.onBookTap,
    required this.onSessionTap,
  });

  final List<SessionDto> sessions;
  final String timeZone;
  final VoidCallback onBookTap;
  final ValueChanged<SessionDto> onSessionTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Buổi học sắp tới', style: theme.textTheme.titleMedium),
            const SizedBox(height: 8),
            if (sessions.isEmpty)
              Wrap(
                crossAxisAlignment: WrapCrossAlignment.center,
                spacing: 4,
                children: [
                  Text(
                    'Chưa có buổi nào.',
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                  TextButton(
                    onPressed: onBookTap,
                    child: const Text('Đặt lịch'),
                  ),
                ],
              )
            else
              for (var i = 0; i < sessions.length; i++) ...[
                if (i > 0) const Divider(height: 1),
                _UpcomingSessionTile(
                  session: sessions[i],
                  timeZone: timeZone,
                  onTap: () => onSessionTap(sessions[i]),
                ),
              ],
          ],
        ),
      ),
    );
  }
}

class _UpcomingSessionTile extends StatelessWidget {
  const _UpcomingSessionTile({
    required this.session,
    required this.timeZone,
    required this.onTap,
  });

  final SessionDto session;
  final String timeZone;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final teacher = session.teacherName?.trim();
    final meta = (teacher != null && teacher.isNotEmpty)
        ? '$teacher • ${session.durationMinutes} phút'
        : '${session.durationMinutes} phút';

    return ListTile(
      contentPadding: EdgeInsets.zero,
      onTap: onTap,
      title: Text(
        DateTimeUtils.formatDateTime(session.startsAt, timeZone: timeZone),
      ),
      subtitle: Padding(
        padding: const EdgeInsets.only(top: 4),
        child: Wrap(
          spacing: 8,
          runSpacing: 4,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            Text(meta),
            StatusBadge(status: session.status.toApi()),
          ],
        ),
      ),
      trailing: const Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text('Xem chi tiết'),
          Icon(Icons.chevron_right),
        ],
      ),
    );
  }
}

class _ErrorState extends StatelessWidget {
  const _ErrorState({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(
              Icons.error_outline,
              size: 48,
              color: theme.colorScheme.error,
            ),
            const SizedBox(height: 12),
            Text(
              message,
              textAlign: TextAlign.center,
              style: theme.textTheme.bodyMedium,
            ),
            const SizedBox(height: 16),
            FilledButton.icon(
              onPressed: onRetry,
              icon: const Icon(Icons.refresh),
              label: const Text('Thử lại'),
            ),
          ],
        ),
      ),
    );
  }
}
