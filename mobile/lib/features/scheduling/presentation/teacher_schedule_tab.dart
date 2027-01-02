import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../core/network/api_error.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../../core/widgets/status_badge.dart';
import '../../auth/providers/auth_provider.dart';
import '../../learning/models/student_summary_dto.dart';
import '../../learning/providers/learning_providers.dart';
import '../models/scheduling_models.dart';
import '../providers/teacher_schedule_provider.dart';
import 'widgets/teacher_session_detail_sheet.dart';

enum TeacherScheduleFilter { upcoming, pendingOutcome, history }

class TeacherScheduleTab extends ConsumerStatefulWidget {
  const TeacherScheduleTab({
    this.onJoinTap,
    this.initialFilter = TeacherScheduleFilter.upcoming,
    super.key,
  });

  final ValueChanged<SessionDto>? onJoinTap;
  final TeacherScheduleFilter initialFilter;

  @override
  ConsumerState<TeacherScheduleTab> createState() => _TeacherScheduleTabState();
}

class _TeacherScheduleTabState extends ConsumerState<TeacherScheduleTab> {
  final GlobalKey<ScaffoldState> _scaffoldKey = GlobalKey<ScaffoldState>();
  late TeacherScheduleFilter _filter;
  int _authEpoch = 0;
  bool _isSheetOpen = false;

  @override
  void initState() {
    super.initState();
    _filter = widget.initialFilter;
  }

  void _showSnackBar(
    ScaffoldMessengerState? messenger,
    ScaffoldState? scaffold,
    String message,
  ) {
    if (messenger != null &&
        messenger.mounted &&
        scaffold != null &&
        scaffold.mounted) {
      messenger.showSnackBar(SnackBar(content: Text(message)));
    }
  }

  Future<void> _openSessionDetail(SessionDto session, String timeZone) async {
    if (_isSheetOpen) return;
    _isSheetOpen = true;
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = _scaffoldKey.currentState;
    final authEpoch = _authEpoch;
    try {
      final outcome = await showModalBottomSheet<TeacherSessionSheetOutcome>(
        context: context,
        isScrollControlled: true,
        useSafeArea: true,
        builder: (_) => TeacherSessionDetailSheet(
          initialSession: session,
          timeZone: timeZone,
          onJoinTap: widget.onJoinTap,
        ),
      );
      if (outcome != null && authEpoch == _authEpoch) {
        final message = outcome == TeacherSessionSheetOutcome.outcomeRecorded
            ? 'Đã chốt kết quả buổi học thành công!'
            : 'Đã báo nghỉ buổi học.';
        _showSnackBar(messenger, scaffold, message);
      }
    } finally {
      _isSheetOpen = false;
    }
  }

  Future<void> _handleRefresh() async {
    final authEpoch = _authEpoch;
    final succeeded = await ref
        .read(teacherScheduleProvider.notifier)
        .refresh();
    if (!mounted || !succeeded || authEpoch != _authEpoch) return;

    final sessions =
        ref.read(teacherScheduleProvider).asData?.value.allSessions ??
        const <SessionDto>[];
    if (sessions.isEmpty) return;

    // Tải lại danh sách học viên nếu lần trước lỗi hoặc có học viên mới chưa nằm
    // trong cache; tải lịch lỗi/offline thì đã thoát ở trên để giữ danh sách cũ.
    final studentsAsync = ref.read(teacherStudentsProvider);
    if (studentsAsync.isLoading) return;
    final knownStudentIds = {
      for (final s in studentsAsync.value ?? const <StudentSummaryDto>[])
        if (s.fullName.trim().isNotEmpty) s.id,
    };
    final hasMissingStudent = sessions.any(
      (s) => !knownStudentIds.contains(s.studentId),
    );
    if (studentsAsync.hasError || hasMissingStudent) {
      await ref.read(teacherStudentsProvider.notifier).refresh();
    }
  }

  Future<void> _handleLoadMore() async {
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = _scaffoldKey.currentState;
    final authEpoch = _authEpoch;
    try {
      await ref.read(teacherScheduleProvider.notifier).loadMoreSessions();
    } catch (error) {
      if (authEpoch == _authEpoch) {
        _showSnackBar(messenger, scaffold, apiErrorMessage(error));
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen<String?>(authProvider.select((s) => s.user?.id), (prev, next) {
      if (prev != next) {
        _authEpoch++;
        if (mounted) {
          setState(() => _filter = widget.initialFilter);
        }
      }
    });

    final timeZone =
        ref.watch(authProvider.select((s) => s.user?.timezone)) ??
        DateTimeUtils.defaultTimeZone;
    final scheduleAsync = ref.watch(teacherScheduleProvider);

    return Scaffold(
      key: _scaffoldKey,
      appBar: AppBar(
        title: const Text('Lịch dạy'),
        actions: [
          IconButton(
            tooltip: 'Tải lại',
            onPressed: _handleRefresh,
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),
      body: scheduleAsync.when(
        loading: () => Semantics(
          container: true,
          liveRegion: true,
          child: const Center(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                CircularProgressIndicator(),
                SizedBox(height: 12),
                Text('Đang tải…'),
              ],
            ),
          ),
        ),
        error: (error, _) => _TeacherScheduleErrorState(
          message: apiErrorMessage(error),
          onRetry: () => ref.read(teacherScheduleProvider.notifier).retry(),
        ),
        data: (data) => _buildContent(context, data, timeZone),
      ),
    );
  }

  Widget _buildContent(
    BuildContext context,
    TeacherScheduleData data,
    String timeZone,
  ) {
    final theme = Theme.of(context);
    final items = switch (_filter) {
      TeacherScheduleFilter.upcoming => data.upcomingSessions,
      TeacherScheduleFilter.pendingOutcome => data.pendingOutcomeSessions,
      TeacherScheduleFilter.history => data.historySessions,
    };
    final emptyMessage = switch (_filter) {
      TeacherScheduleFilter.upcoming => 'Chưa có buổi dạy sắp tới.',
      TeacherScheduleFilter.pendingOutcome =>
        'Không có buổi nào chờ chốt kết quả.',
      TeacherScheduleFilter.history => 'Chưa có lịch sử buổi dạy.',
    };
    // API `/sessions` chỉ trả `studentId`; chỉ tải tên khi có buổi dạy (BUG-06).
    final studentNames = <String, String>{
      if (data.allSessions.isNotEmpty)
        for (final s
            in ref.watch(teacherStudentsProvider).value ??
                const <StudentSummaryDto>[])
          if (s.fullName.trim().isNotEmpty) s.id: s.fullName.trim(),
    };

    return RefreshIndicator(
      onRefresh: _handleRefresh,
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(16),
        children: [
          if (data.pendingOutcomeSessions.isNotEmpty &&
              _filter != TeacherScheduleFilter.pendingOutcome) ...[
            Card(
              color: theme.colorScheme.secondaryContainer,
              child: Semantics(
                button: true,
                hint: 'Mở danh sách chờ chốt kết quả',
                child: InkWell(
                  key: const ValueKey('pending_outcome_banner'),
                  borderRadius: BorderRadius.circular(12),
                  onTap: () => setState(
                    () => _filter = TeacherScheduleFilter.pendingOutcome,
                  ),
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(minHeight: 48),
                    child: Padding(
                      padding: const EdgeInsets.all(14),
                      child: Row(
                        crossAxisAlignment: CrossAxisAlignment.center,
                        children: [
                          Icon(
                            Icons.assignment_late_outlined,
                            color: theme.colorScheme.onSecondaryContainer,
                          ),
                          const SizedBox(width: 10),
                          Expanded(
                            child: Text(
                              'Có ${data.pendingOutcomeSessions.length} buổi đã kết thúc đang chờ chốt kết quả.',
                              style: theme.textTheme.bodyMedium?.copyWith(
                                color: theme.colorScheme.onSecondaryContainer,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                          ),
                          Icon(
                            Icons.chevron_right,
                            color: theme.colorScheme.onSecondaryContainer,
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
            const SizedBox(height: 12),
          ],
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              ChoiceChip(
                key: const ValueKey('filter_teacher_upcoming'),
                label: Text('Sắp tới (${data.upcomingSessions.length})'),
                selected: _filter == TeacherScheduleFilter.upcoming,
                onSelected: (_) =>
                    setState(() => _filter = TeacherScheduleFilter.upcoming),
              ),
              ChoiceChip(
                key: const ValueKey('filter_teacher_pending'),
                label: Text('Chờ chốt (${data.pendingOutcomeSessions.length})'),
                selected: _filter == TeacherScheduleFilter.pendingOutcome,
                onSelected: (_) => setState(
                  () => _filter = TeacherScheduleFilter.pendingOutcome,
                ),
              ),
              ChoiceChip(
                key: const ValueKey('filter_teacher_history'),
                label: Text('Lịch sử (${data.historySessions.length})'),
                selected: _filter == TeacherScheduleFilter.history,
                onSelected: (_) =>
                    setState(() => _filter = TeacherScheduleFilter.history),
              ),
            ],
          ),
          const SizedBox(height: 12),
          if (items.isEmpty)
            Semantics(
              container: true,
              liveRegion: true,
              child: Card(
                child: Padding(
                  padding: const EdgeInsets.all(20),
                  child: Text(
                    emptyMessage,
                    textAlign: TextAlign.center,
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                ),
              ),
            )
          else
            for (final session in items) ...[
              _TeacherSessionCard(
                session: session,
                studentName: studentNames[session.studentId],
                timeZone: timeZone,
                isPendingOutcome:
                    _filter == TeacherScheduleFilter.pendingOutcome,
                onTap: () => _openSessionDetail(session, timeZone),
              ),
              const SizedBox(height: 8),
            ],
          if (_filter == TeacherScheduleFilter.history &&
              data.hasMoreSessions) ...[
            const SizedBox(height: 8),
            OutlinedButton.icon(
              key: const ValueKey('teacher_load_more_button'),
              onPressed: data.isLoadingMore ? null : _handleLoadMore,
              icon: data.isLoadingMore
                  ? const SizedBox(
                      width: 16,
                      height: 16,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.expand_more),
              label: Semantics(
                liveRegion: data.isLoadingMore,
                child: Text(
                  data.isLoadingMore ? 'Đang tải thêm…' : 'Tải thêm lịch sử',
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class _TeacherSessionCard extends StatelessWidget {
  const _TeacherSessionCard({
    required this.session,
    required this.studentName,
    required this.timeZone,
    required this.isPendingOutcome,
    required this.onTap,
  });

  final SessionDto session;
  final String? studentName;
  final String timeZone;
  final bool isPendingOutcome;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final dateLabel = DateTimeUtils.formatDate(
      session.startsAt,
      timeZone: timeZone,
    );
    final startLabel = DateTimeUtils.formatTime(
      session.startsAt,
      timeZone: timeZone,
    );
    final endLabel = DateTimeUtils.formatTime(
      session.endsAt,
      timeZone: timeZone,
    );

    return Card(
      child: MergeSemantics(
      child: Semantics(
        button: true,
        hint: 'Mở chi tiết buổi dạy',
        child: InkWell(
          key: ValueKey('teacher_session_card_${session.id}'),
          borderRadius: BorderRadius.circular(12),
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Wrap(
                  spacing: 8,
                  runSpacing: 4,
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Text(
                      '$dateLabel · $startLabel - $endLabel',
                      style: theme.textTheme.titleSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    StatusBadge(status: session.status.toApi()),
                  ],
                ),
                const SizedBox(height: 6),
                  Text(
                    studentName != null
                        ? 'Học viên: $studentName'
                        : 'Chưa rõ tên học viên',
                    style: theme.textTheme.bodyMedium,
                  ),
                  const SizedBox(height: 6),
                Wrap(
                  spacing: 8,
                  runSpacing: 4,
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Text(
                      'Thời lượng: ${session.durationMinutes} phút',
                      style: theme.textTheme.bodySmall?.copyWith(
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                    if (isPendingOutcome)
                      Text(
                        'Cần chốt kết quả',
                        style: theme.textTheme.labelSmall?.copyWith(
                          color: theme.colorScheme.onSurfaceVariant,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                  ],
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

class _TeacherScheduleErrorState extends StatelessWidget {
  const _TeacherScheduleErrorState({
    required this.message,
    required this.onRetry,
  });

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
            Semantics(
              container: true,
              liveRegion: true,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.error_outline,
                    size: 40,
                    color: theme.colorScheme.error,
                  ),
                  const SizedBox(height: 12),
                  Text(
                    message,
                    textAlign: TextAlign.center,
                    style: theme.textTheme.bodyMedium,
                  ),
                ],
              ),
            ),
            const SizedBox(height: 16),
            FilledButton.icon(
              key: const ValueKey('teacher_schedule_retry_button'),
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
