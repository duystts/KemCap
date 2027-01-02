import 'dart:async';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../../core/utils/date_time_utils.dart';
import '../../../../core/widgets/status_badge.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../learning/models/student_summary_dto.dart';
import '../../../learning/providers/learning_providers.dart';
import '../../models/scheduling_models.dart';
import '../../providers/student_home_provider.dart';
import '../../providers/teacher_schedule_provider.dart';

enum TeacherSessionSheetOutcome { outcomeRecorded, cancelled }

class TeacherSessionDetailSheet extends ConsumerStatefulWidget {
  const TeacherSessionDetailSheet({
    required this.initialSession,
    required this.timeZone,
    this.onJoinTap,
    super.key,
  });

  static const int maxTextLength = 2000;
  static const Duration roomOpenBefore = Duration(minutes: 10);
  static const Duration roomCloseAfter = Duration(minutes: 15);

  final SessionDto initialSession;
  final String timeZone;
  final ValueChanged<SessionDto>? onJoinTap;

  @override
  ConsumerState<TeacherSessionDetailSheet> createState() =>
      _TeacherSessionDetailSheetState();
}

const _outcomeOptions = [
  (
    status: SessionStatus.completed,
    label: 'Hoàn thành tốt',
    description: 'Buổi học diễn ra thành công theo đúng kế hoạch.',
  ),
  (
    status: SessionStatus.studentNoShow,
    label: 'Học viên vắng mặt',
    description:
        'Học viên không vào lớp sau 15 phút. Buổi học vẫn bị tính trừ vào gói.',
  ),
  (
    status: SessionStatus.teacherAbsent,
    label: 'Giáo viên vắng / sự cố',
    description:
        'Giáo viên có việc đột xuất hoặc vắng. Buổi học sẽ được hoàn lại cho học viên.',
  ),
  (
    status: SessionStatus.interrupted,
    label: 'Gián đoạn kỹ thuật',
    description:
        'Mất mạng, sự cố âm thanh nghiêm trọng. Chuyển giáo vụ xem xét bù buổi.',
  ),
];

const _finalizedStatuses = {
  SessionStatus.completed,
  SessionStatus.studentNoShow,
  SessionStatus.teacherAbsent,
  SessionStatus.interrupted,
};

class _TeacherSessionDetailSheetState
    extends ConsumerState<TeacherSessionDetailSheet> {
  final TextEditingController _outcomeNoteController = TextEditingController();
  final TextEditingController _cancelReasonController = TextEditingController();
  final GlobalKey _errorBannerKey = GlobalKey();
  final GlobalKey _cancelConfirmKey = GlobalKey();
  SessionStatus _selectedOutcome = SessionStatus.completed;
  bool _confirmCancel = false;
  bool _isSubmittingOutcome = false;
  bool _isCancelling = false;
  bool _authChanged = false;
  String? _actionError;

  @override
  void dispose() {
    _outcomeNoteController.dispose();
    _cancelReasonController.dispose();
    super.dispose();
  }

  void _scrollToKey(GlobalKey key) {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final ctx = key.currentContext;
      if (ctx != null && ctx.mounted) {
        Scrollable.ensureVisible(
          ctx,
          duration: const Duration(milliseconds: 200),
        );
      }
    });
  }

  void _setErrorAndScroll(String message) {
    setState(() => _actionError = message);
    _scrollToKey(_errorBannerKey);
  }

  Future<void> _handleRecordOutcome(SessionDto session) async {
    if (_isSubmittingOutcome || _isCancelling || _authChanged) return;
    final submitUserId = ref.read(authProvider).user?.id;
    setState(() {
      _isSubmittingOutcome = true;
      _actionError = null;
    });
    try {
      await ref
          .read(teacherScheduleProvider.notifier)
          .recordOutcome(
            sessionId: session.id,
            outcome: _selectedOutcome,
            note: _outcomeNoteController.text.trim(),
          );
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != submitUserId) {
        return;
      }
      Navigator.of(context).pop(TeacherSessionSheetOutcome.outcomeRecorded);
    } on ApiError catch (error) {
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != submitUserId) {
        return;
      }
      _setErrorAndScroll(apiErrorMessage(error));
      if (error.code == 'INVALID_STATE_TRANSITION' ||
          error.code == 'SLOT_TAKEN' ||
          error.code == 'CONCURRENT_MODIFICATION') {
        unawaited(ref.read(teacherScheduleProvider.notifier).refresh());
      }
    } catch (error) {
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != submitUserId) {
        return;
      }
      _setErrorAndScroll(apiErrorMessage(error));
    } finally {
      if (mounted) {
        setState(() => _isSubmittingOutcome = false);
      }
    }
  }

  Future<void> _handleCancel(SessionDto session) async {
    if (_isCancelling || _isSubmittingOutcome || _authChanged) return;
    final submitUserId = ref.read(authProvider).user?.id;
    final trimmed = _cancelReasonController.text.trim();
    final effectiveReason = trimmed.isEmpty ? null : trimmed;

    setState(() {
      _isCancelling = true;
      _actionError = null;
    });
    try {
      await ref
          .read(teacherScheduleProvider.notifier)
          .cancelSession(sessionId: session.id, reason: effectiveReason);
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != submitUserId) {
        return;
      }
      Navigator.of(context).pop(TeacherSessionSheetOutcome.cancelled);
    } on ApiError catch (error) {
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != submitUserId) {
        return;
      }
      _setErrorAndScroll(apiErrorMessage(error));
      if (error.code == 'INVALID_STATE_TRANSITION' ||
          error.code == 'CONCURRENT_MODIFICATION') {
        unawaited(ref.read(teacherScheduleProvider.notifier).refresh());
      }
    } catch (error) {
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != submitUserId) {
        return;
      }
      _setErrorAndScroll(apiErrorMessage(error));
    } finally {
      if (mounted) {
        setState(() => _isCancelling = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    // Khóa vĩnh viễn sheet khi tài khoản từng rời khỏi giáo viên ban đầu (kể cả quay lại cùng ID).
    ref.listen<String?>(authProvider.select((s) => s.user?.id), (prev, next) {
      if (next != widget.initialSession.teacherId && !_authChanged) {
        _outcomeNoteController.clear();
        _cancelReasonController.clear();
        if (mounted) {
          setState(() {
            _authChanged = true;
            _confirmCancel = false;
            _actionError = null;
          });
        }
      }
    });

    final userId = ref.watch(authProvider.select((s) => s.user?.id));
    final viewInsetsBottom = MediaQuery.viewInsetsOf(context).bottom;

    if (_authChanged ||
        userId == null ||
        userId != widget.initialSession.teacherId) {
      return Semantics(
        namesRoute: true,
        label: 'Chi tiết buổi dạy',
        child: SafeArea(
          child: SingleChildScrollView(
            padding: EdgeInsets.fromLTRB(16, 16, 16, 16 + viewInsetsBottom),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Semantics(
                        header: true,
                        child: Text(
                          'Chi tiết buổi dạy',
                          style: theme.textTheme.titleLarge,
                        ),
                      ),
                    ),
                    IconButton(
                      tooltip: 'Đóng',
                      onPressed: () => Navigator.of(context).maybePop(),
                      icon: const Icon(Icons.close),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                const _InlineErrorBanner(
                  key: ValueKey('teacher_session_auth_changed'),
                  message:
                      'Phiên đăng nhập đã thay đổi. Vui lòng đóng màn hình này.',
                ),
              ],
            ),
          ),
        ),
      );
    }

    final scheduleData = ref.watch(teacherScheduleProvider).asData?.value;
    final session =
        scheduleData?.sessionById(widget.initialSession.id) ??
        widget.initialSession;
    final isServerPending =
        scheduleData?.pendingOutcomeSessions.any((s) => s.id == session.id) ??
        false;
    final now = ref.watch(schedulingClockProvider)().toUtc();
    final timeZone = widget.timeZone;
    final trimmedCancelReason = session.cancelReason?.trim();
    final busy = _isSubmittingOutcome || _isCancelling;
    final students =
        ref.watch(teacherStudentsProvider).value ?? const <StudentSummaryDto>[];
    String? resolvedStudentName;
    for (final s in students) {
      if (s.id == session.studentId && s.fullName.trim().isNotEmpty) {
        resolvedStudentName = s.fullName.trim();
        break;
      }
    }

    return Semantics(
      namesRoute: true,
      label: 'Chi tiết buổi dạy',
      child: SafeArea(
        child: SingleChildScrollView(
          padding: EdgeInsets.fromLTRB(16, 16, 16, 16 + viewInsetsBottom),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(
                    child: Wrap(
                      spacing: 8,
                      runSpacing: 6,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        Semantics(
                          header: true,
                          child: Text(
                            'Chi tiết buổi dạy',
                            style: theme.textTheme.titleLarge,
                          ),
                        ),
                        StatusBadge(status: session.status.toApi()),
                      ],
                    ),
                  ),
                  IconButton(
                    tooltip: 'Đóng',
                    onPressed: () => Navigator.of(context).maybePop(),
                    icon: const Icon(Icons.close),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              Card(
                child: MergeSemantics(
                  child: Padding(
                    padding: const EdgeInsets.all(16),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          DateTimeUtils.formatDate(
                            session.startsAt,
                            timeZone: timeZone,
                          ),
                          style: theme.textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          '${DateTimeUtils.formatTime(session.startsAt, timeZone: timeZone)} - '
                          '${DateTimeUtils.formatTime(session.endsAt, timeZone: timeZone)} '
                          '(${session.durationMinutes} phút · ${DateTimeUtils.utcOffsetLabel(timeZone)})',
                          style: theme.textTheme.bodyMedium?.copyWith(
                            color: theme.colorScheme.onSurfaceVariant,
                          ),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          resolvedStudentName != null
                              ? 'Học viên: $resolvedStudentName'
                              : 'Chưa rõ tên học viên',
                          key: const ValueKey('teacher_sheet_student_name'),
                          style: theme.textTheme.bodyMedium,
                        ),
                      ],
                    ),
                  ),
                ),
              ),
              if (_actionError != null) ...[
                const SizedBox(height: 12),
                KeyedSubtree(
                  key: _errorBannerKey,
                  child: _InlineErrorBanner(
                    key: const ValueKey('teacher_sheet_error'),
                    message: _actionError!,
                  ),
                ),
              ],
              if (trimmedCancelReason != null &&
                  trimmedCancelReason.isNotEmpty) ...[
                const SizedBox(height: 12),
                Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: theme.colorScheme.errorContainer,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Lý do báo nghỉ / hủy buổi',
                        style: theme.textTheme.labelLarge?.copyWith(
                          color: theme.colorScheme.onErrorContainer,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        trimmedCancelReason,
                        style: theme.textTheme.bodyMedium?.copyWith(
                          color: theme.colorScheme.onErrorContainer,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
              if (session.status == SessionStatus.interrupted &&
                  session.interruptionDecision ==
                      InterruptionDecision.makeUp) ...[
                const SizedBox(height: 12),
                Container(
                  key: const ValueKey('teacher_interrupted_makeup_note'),
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: theme.colorScheme.secondaryContainer,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Icon(
                        Icons.info_outline,
                        color: theme.colorScheme.onSecondaryContainer,
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          'Buổi học gián đoạn này đã được giáo vụ quyết định xếp bù cho học viên.',
                          style: theme.textTheme.bodyMedium?.copyWith(
                            color: theme.colorScheme.onSecondaryContainer,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
              if (session.status == SessionStatus.booked) ...[
                const SizedBox(height: 12),
                _buildRoomSection(context, session, now),
                const SizedBox(height: 12),
                _buildOutcomeSection(
                  context,
                  session,
                  now,
                  busy,
                  isServerPending: isServerPending,
                ),
                const SizedBox(height: 12),
                _buildCancelSection(context, session, busy),
              ] else if (_finalizedStatuses.contains(session.status) &&
                  session.cancelledBy == null) ...[
                const SizedBox(height: 12),
                Container(
                  key: const ValueKey('outcome_locked_note'),
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: theme.colorScheme.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Icon(
                        Icons.lock_outline,
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                      const SizedBox(width: 8),
                      const Expanded(
                        child: Text(
                          'Buổi đã chốt kết quả. Nếu cần sửa, vui lòng liên hệ giáo vụ.',
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildRoomSection(
    BuildContext context,
    SessionDto session,
    DateTime nowUtc,
  ) {
    final theme = Theme.of(context);
    final startsAt = session.startsAt.toUtc();
    final endsAt = session.endsAt.toUtc();
    final opensAt = startsAt.subtract(TeacherSessionDetailSheet.roomOpenBefore);
    final closesAt = endsAt.add(TeacherSessionDetailSheet.roomCloseAfter);
    final isRoomOpen =
        !nowUtc.isBefore(opensAt) && nowUtc.isBefore(closesAt);
    final isRoomClosed = !nowUtc.isBefore(closesAt);
    final canJoin = isRoomOpen && widget.onJoinTap != null;

    final description = canJoin
        ? 'Phòng học đã mở, bạn có thể tham gia ngay.'
        : isRoomOpen
        ? 'Phòng học đã mở nhưng chưa được nối trong phiên bản màn hình này.'
        : isRoomClosed
        ? 'Phòng học đã đóng sau giờ kết thúc buổi học.'
        : 'Phòng học sẽ mở tự động trước giờ học 10 phút.';
    final buttonLabel = canJoin
        ? 'Tham gia lớp học ngay'
        : isRoomOpen
        ? 'Chưa thể vào lớp'
        : isRoomClosed
        ? 'Phòng học đã đóng'
        : 'Phòng học chưa tới giờ mở';

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Semantics(
              header: true,
              child: Text(
                'Phòng học trực tuyến',
                style: theme.textTheme.titleMedium,
              ),
            ),
            const SizedBox(height: 4),
            Text(
              description,
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
            const SizedBox(height: 12),
            FilledButton.icon(
              key: const ValueKey('teacher_join_room_button'),
              onPressed: canJoin ? () => widget.onJoinTap!(session) : null,
              icon: const Icon(Icons.videocam_outlined),
              label: Text(buttonLabel),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildOutcomeSection(
    BuildContext context,
    SessionDto session,
    DateTime nowUtc,
    bool busy, {
    required bool isServerPending,
  }) {
    final theme = Theme.of(context);
    if (!isServerPending && nowUtc.isBefore(session.startsAt.toUtc())) {
      return Container(
        key: const ValueKey('outcome_not_started_note'),
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: theme.colorScheme.surfaceContainerHighest,
          borderRadius: BorderRadius.circular(12),
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(
              Icons.schedule_outlined,
              color: theme.colorScheme.onSurfaceVariant,
            ),
            const SizedBox(width: 8),
            const Expanded(
              child: Text(
                'Buổi học chưa diễn ra. Bạn chỉ có thể chốt kết quả sau khi buổi học bắt đầu.',
              ),
            ),
          ],
        ),
      );
    }

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Semantics(
              header: true,
              child: Text(
                'Chốt kết quả buổi học',
                style: theme.textTheme.titleMedium,
              ),
            ),
            const SizedBox(height: 8),
            for (final item in _outcomeOptions) ...[
              _OutcomeOptionTile(
                key: ValueKey('outcome_option_${item.status.toApi()}'),
                label: item.label,
                description: item.description,
                selected: _selectedOutcome == item.status,
                enabled: !busy,
                onTap: () => setState(() => _selectedOutcome = item.status),
              ),
              const SizedBox(height: 8),
            ],
            const SizedBox(height: 4),
            TextField(
              key: const ValueKey('outcome_note_input'),
              controller: _outcomeNoteController,
              enabled: !busy,
              maxLines: 2,
              maxLength: TeacherSessionDetailSheet.maxTextLength,
              decoration: const InputDecoration(
                labelText: 'Ghi chú kết quả (không bắt buộc)',
                border: OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 8),
            FilledButton(
              key: const ValueKey('confirm_outcome_button'),
              onPressed: busy ? null : () => _handleRecordOutcome(session),
              child: Semantics(
                liveRegion: _isSubmittingOutcome,
                child: Text(
                  _isSubmittingOutcome ? 'Đang lưu…' : 'Xác nhận chốt kết quả',
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildCancelSection(
    BuildContext context,
    SessionDto session,
    bool busy,
  ) {
    final theme = Theme.of(context);
    if (!_confirmCancel) {
      return OutlinedButton.icon(
        key: const ValueKey('open_teacher_cancel_button'),
        style: OutlinedButton.styleFrom(
          foregroundColor: theme.colorScheme.error,
          side: BorderSide(color: theme.colorScheme.error),
        ),
        onPressed: busy
            ? null
            : () {
                setState(() {
                  _confirmCancel = true;
                  _actionError = null;
                });
                _scrollToKey(_cancelConfirmKey);
              },
        icon: const Icon(Icons.event_busy_outlined),
        label: const Text('Báo nghỉ / Hủy buổi'),
      );
    }

    return Container(
      key: _cancelConfirmKey,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: theme.colorScheme.errorContainer,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: theme.colorScheme.error),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Semantics(
            header: true,
            child: Text(
              'Xác nhận báo nghỉ buổi dạy',
              style: theme.textTheme.titleMedium?.copyWith(
                color: theme.colorScheme.onErrorContainer,
              ),
            ),
          ),
          const SizedBox(height: 6),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(
                Icons.warning_amber_rounded,
                color: theme.colorScheme.onErrorContainer,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  'Buổi sẽ được ghi nhận là giáo viên vắng và hoàn lại 1 buổi cho học viên.',
                  style: theme.textTheme.bodySmall?.copyWith(
                    color: theme.colorScheme.onErrorContainer,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          TextField(
            key: const ValueKey('teacher_cancel_reason_input'),
            controller: _cancelReasonController,
            enabled: !busy,
            maxLines: 2,
            maxLength: TeacherSessionDetailSheet.maxTextLength,
            decoration: InputDecoration(
              labelText: 'Lý do báo nghỉ (không bắt buộc)',
              counterStyle: TextStyle(
                color: theme.colorScheme.onErrorContainer,
              ),
              filled: true,
              fillColor: theme.colorScheme.surface,
              border: const OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 8),
          Wrap(
            alignment: WrapAlignment.end,
            spacing: 8,
            runSpacing: 8,
            children: [
              TextButton(
                style: TextButton.styleFrom(
                  foregroundColor: theme.colorScheme.onErrorContainer,
                ),
                onPressed: busy
                    ? null
                    : () => setState(() {
                        _confirmCancel = false;
                        _actionError = null;
                      }),
                child: const Text('Giữ lịch dạy'),
              ),
              FilledButton(
                key: const ValueKey('confirm_teacher_cancel_button'),
                style: FilledButton.styleFrom(
                  backgroundColor: theme.colorScheme.error,
                  foregroundColor: theme.colorScheme.onError,
                ),
                onPressed: busy ? null : () => _handleCancel(session),
                child: Semantics(
                  liveRegion: _isCancelling,
                  child: Text(
                    _isCancelling ? 'Đang xử lý…' : 'Xác nhận báo nghỉ',
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _OutcomeOptionTile extends StatelessWidget {
  const _OutcomeOptionTile({
    required this.label,
    required this.description,
    required this.selected,
    required this.enabled,
    required this.onTap,
    super.key,
  });

  final String label;
  final String description;
  final bool selected;
  final bool enabled;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Semantics(
      container: true,
      inMutuallyExclusiveGroup: true,
      checked: selected,
      enabled: enabled,
      child: Opacity(
        opacity: enabled ? 1.0 : 0.6,
        child: Material(
          color: selected
              ? theme.colorScheme.primaryContainer
              : theme.colorScheme.surface,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(12),
            side: BorderSide(
              color: selected
                  ? theme.colorScheme.primary
                  : theme.colorScheme.outline,
              width: selected ? 2 : 1,
            ),
          ),
          child: InkWell(
            borderRadius: BorderRadius.circular(12),
            onTap: enabled ? onTap : null,
            child: ConstrainedBox(
              constraints: const BoxConstraints(minHeight: 52),
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Icon(
                      selected
                          ? Icons.check_circle
                          : Icons.radio_button_unchecked,
                      color: selected
                          ? theme.colorScheme.primary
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
                              fontWeight: FontWeight.w700,
                              color: selected
                                  ? theme.colorScheme.onPrimaryContainer
                                  : theme.colorScheme.onSurface,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            description,
                            style: theme.textTheme.bodySmall?.copyWith(
                              color: selected
                                  ? theme.colorScheme.onPrimaryContainer
                                  : theme.colorScheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _InlineErrorBanner extends StatelessWidget {
  const _InlineErrorBanner({required this.message, super.key});

  final String message;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Semantics(
      container: true,
      liveRegion: true,
      child: Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: theme.colorScheme.errorContainer,
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: theme.colorScheme.error),
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(
              Icons.error_outline,
              color: theme.colorScheme.onErrorContainer,
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Text(
                message,
                style: theme.textTheme.bodyMedium?.copyWith(
                  color: theme.colorScheme.onErrorContainer,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
