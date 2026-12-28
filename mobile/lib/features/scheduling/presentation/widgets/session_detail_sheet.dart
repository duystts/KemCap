import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../../core/utils/date_time_utils.dart';
import '../../../../core/widgets/status_badge.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../models/scheduling_models.dart';
import '../../providers/student_home_provider.dart';
import '../../providers/student_schedule_provider.dart';
import 'session_feedback_card.dart';
import 'slot_picker.dart';

enum SessionSheetOutcome { cancelled, rescheduled }

class SessionDetailSheet extends ConsumerStatefulWidget {
  const SessionDetailSheet({
    required this.initialSession,
    required this.timeZone,
    this.onJoinTap,
    super.key,
  });

  static const String defaultStudentCancelReason = 'Học viên yêu cầu hủy';
  static const int maxCancelReasonLength = 2000;
  static const Duration roomOpenBefore = Duration(minutes: 10);
  static const Duration roomCloseAfter = Duration(minutes: 15);

  final SessionDto initialSession;
  final String timeZone;
  final ValueChanged<SessionDto>? onJoinTap;

  @override
  ConsumerState<SessionDetailSheet> createState() => _SessionDetailSheetState();
}

class _SessionDetailSheetState extends ConsumerState<SessionDetailSheet> {
  final TextEditingController _cancelReasonController = TextEditingController();
  bool _confirmCancel = false;
  bool _isCancelling = false;
  bool _rescheduleOpen = false;
  bool _isRescheduling = false;
  SlotDto? _rescheduleSlot;
  int _rescheduleSlotsToken = 0;
  String? _actionError;
  String? _feedbackError;

  @override
  void dispose() {
    _cancelReasonController.dispose();
    super.dispose();
  }

  Future<void> _handleCancel(SessionDto session) async {
    if (_isCancelling || _isRescheduling) return;
    final rawReason = _cancelReasonController.text.trim();
    final effectiveReason = rawReason.isEmpty
        ? SessionDetailSheet.defaultStudentCancelReason
        : rawReason;

    setState(() {
      _isCancelling = true;
      _actionError = null;
    });
    try {
      await ref
          .read(studentScheduleProvider.notifier)
          .cancelSession(sessionId: session.id, reason: effectiveReason);
      if (mounted) {
        Navigator.of(context).pop(SessionSheetOutcome.cancelled);
      }
    } catch (error) {
      if (mounted) {
        setState(() => _actionError = apiErrorMessage(error));
      }
    } finally {
      if (mounted) {
        setState(() => _isCancelling = false);
      }
    }
  }

  Future<void> _handleReschedule(SessionDto session) async {
    final slot = _rescheduleSlot;
    if (_isRescheduling || _isCancelling || slot == null) return;

    setState(() {
      _isRescheduling = true;
      _actionError = null;
    });
    try {
      await ref
          .read(studentScheduleProvider.notifier)
          .rescheduleSession(sessionId: session.id, newStartsAt: slot.startsAt);
      if (mounted) {
        Navigator.of(context).pop(SessionSheetOutcome.rescheduled);
      }
    } on ApiError catch (error) {
      if (mounted) {
        setState(() {
          _actionError = apiErrorMessage(error);
          if (error.code == 'SLOT_TAKEN') {
            if (_rescheduleSlot == slot) {
              _rescheduleSlot = null;
            }
            _rescheduleSlotsToken++;
          } else if (error.code == 'CANCEL_WINDOW_PASSED') {
            _rescheduleOpen = false;
            _rescheduleSlot = null;
          }
        });
        if (error.code == 'CANCEL_WINDOW_PASSED') {
          ref.invalidate(cancelPreviewProvider(session.id));
        }
      }
    } catch (error) {
      if (mounted) {
        setState(() => _actionError = apiErrorMessage(error));
      }
    } finally {
      if (mounted) {
        setState(() => _isRescheduling = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final userId = ref.watch(authProvider.select((s) => s.user?.id));
    final viewInsetsBottom = MediaQuery.viewInsetsOf(context).bottom;

    if (userId == null || userId != widget.initialSession.studentId) {
      return SafeArea(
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
                        'Chi tiết buổi học',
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
                key: ValueKey('session_auth_changed_banner'),
                message: 'Phiên đăng nhập đã thay đổi. Vui lòng đóng màn hình này.',
              ),
            ],
          ),
        ),
      );
    }

    final scheduleData = ref.watch(studentScheduleProvider).asData?.value;
    final session =
        scheduleData?.sessionById(widget.initialSession.id) ??
        widget.initialSession;
    final existingFeedback =
        scheduleData?.submittedFeedbackBySessionId[session.id];
    final now = ref.watch(schedulingClockProvider)().toUtc();
    final timeZone = widget.timeZone;
    final trimmedCancelReason = session.cancelReason?.trim();

    return SafeArea(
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
                          'Chi tiết buổi học',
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
                    ],
                  ),
                ),
              ),
            ),
            if (_actionError != null) ...[
              const SizedBox(height: 12),
              _InlineErrorBanner(
                key: const ValueKey('session_sheet_error'),
                message: _actionError!,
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
                      'Lý do hủy buổi',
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
                key: const ValueKey('interrupted_makeup_note'),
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
                        'Buổi học gián đoạn này đã được hoàn lại 1 buổi vào gói.',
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
              if (!now.isBefore(session.startsAt.toUtc()))
                Container(
                  key: const ValueKey('past_booked_note'),
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: theme.colorScheme.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Text(
                    'Buổi học đã bắt đầu hoặc đã kết thúc, đang chờ giáo viên chốt kết quả.',
                    style: theme.textTheme.bodyMedium,
                  ),
                )
              else
                _buildCancelAndRescheduleSection(context, session),
            ],
            if (session.status == SessionStatus.completed &&
                (existingFeedback != null || session.canRate(now))) ...[
              const SizedBox(height: 12),
              if (_feedbackError != null && existingFeedback == null) ...[
                _InlineErrorBanner(
                  key: const ValueKey('detail_feedback_error'),
                  message: _feedbackError!,
                ),
                const SizedBox(height: 8),
              ],
              SessionFeedbackCard(
                key: ValueKey('detail_feedback_card_${session.id}'),
                session: session,
                timeZone: timeZone,
                existingFeedback: existingFeedback,
                onSubmit: (stars, comment) async {
                  if (mounted) {
                    setState(() => _feedbackError = null);
                  }
                  try {
                    await ref
                        .read(studentScheduleProvider.notifier)
                        .submitFeedback(
                          sessionId: session.id,
                          stars: stars,
                          comment: comment,
                        );
                  } on ApiError catch (error) {
                    if (mounted && error.code != 'FEEDBACK_EXISTS') {
                      setState(() => _feedbackError = apiErrorMessage(error));
                    }
                    rethrow;
                  } catch (error) {
                    if (mounted) {
                      setState(() => _feedbackError = apiErrorMessage(error));
                    }
                    rethrow;
                  }
                },
              ),
            ],
          ],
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
    final opensAt = startsAt.subtract(SessionDetailSheet.roomOpenBefore);
    final closesAt = endsAt.add(SessionDetailSheet.roomCloseAfter);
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
              key: const ValueKey('join_room_button'),
              onPressed: canJoin ? () => widget.onJoinTap!(session) : null,
              icon: const Icon(Icons.videocam_outlined),
              label: Text(buttonLabel),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildCancelAndRescheduleSection(
    BuildContext context,
    SessionDto session,
  ) {
    final theme = Theme.of(context);
    final previewAsync = ref.watch(cancelPreviewProvider(session.id));

    return previewAsync.when(
      loading: () => Semantics(
        container: true,
        liveRegion: true,
        child: Container(
          key: const ValueKey('cancel_preview_loading'),
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: theme.colorScheme.surfaceContainerLowest,
            borderRadius: BorderRadius.circular(12),
            border: Border.all(color: theme.colorScheme.outlineVariant),
          ),
          child: const Row(
            children: [
              SizedBox(
                width: 20,
                height: 20,
                child: CircularProgressIndicator(strokeWidth: 2),
              ),
              SizedBox(width: 12),
              Expanded(child: Text('Đang kiểm tra chính sách hủy / đổi lịch…')),
            ],
          ),
        ),
      ),
      error: (error, _) => _buildPreviewError(context, session.id, error),
      data: (preview) {
        if (preview == null) {
          return _buildPreviewError(
            context,
            session.id,
            const ApiError(
              status: 0,
              code: 'PREVIEW_UNAVAILABLE',
              message: 'Không thể tải chính sách hủy / đổi lịch.',
            ),
          );
        }

        final cutoffLabel = DateTimeUtils.formatDateTime(
          preview.cutoffAt,
          timeZone: widget.timeZone,
        );
        final busy = _isCancelling || _isRescheduling;

        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (preview.willConsume)
              Container(
                key: const ValueKey('cancel_late_warning'),
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: theme.colorScheme.errorContainer,
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: theme.colorScheme.error),
                ),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Icon(
                      Icons.warning_amber_rounded,
                      color: theme.colorScheme.onErrorContainer,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Hủy muộn (dưới 12 tiếng): Bạn vẫn sẽ bị tính trừ 1 buổi học.',
                            style: theme.textTheme.bodyMedium?.copyWith(
                              fontWeight: FontWeight.w700,
                              color: theme.colorScheme.onErrorContainer,
                            ),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            'Hạn chót hoàn buổi: $cutoffLabel',
                            style: theme.textTheme.bodySmall?.copyWith(
                              color: theme.colorScheme.onErrorContainer,
                            ),
                          ),
                          const SizedBox(height: 6),
                          Text(
                            'Đã quá hạn đổi lịch. Bạn vẫn có thể hủy muộn và bị tính 1 buổi.',
                            style: theme.textTheme.bodySmall?.copyWith(
                              color: theme.colorScheme.onErrorContainer,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              )
            else ...[
              Container(
                key: const ValueKey('cancel_ontime_info'),
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: theme.colorScheme.surfaceContainerHighest,
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Icon(
                      Icons.info_outline,
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Hủy đúng hạn (trên 12 tiếng): Bạn sẽ được hoàn lại 1 buổi vào gói.',
                            style: theme.textTheme.bodyMedium?.copyWith(
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            'Hạn chót đổi/hủy không mất buổi: $cutoffLabel',
                            style: theme.textTheme.bodySmall?.copyWith(
                              color: theme.colorScheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 12),
              if (!_rescheduleOpen)
                OutlinedButton.icon(
                  key: const ValueKey('open_reschedule_button'),
                  onPressed: busy
                      ? null
                      : () => setState(() {
                          _rescheduleOpen = true;
                          _confirmCancel = false;
                          _actionError = null;
                        }),
                  icon: const Icon(Icons.event_repeat_outlined),
                  label: const Text('Đổi lịch'),
                )
              else
                Container(
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(color: theme.colorScheme.outlineVariant),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Semantics(
                        header: true,
                        child: Text(
                          'Đổi lịch buổi học',
                          style: theme.textTheme.titleMedium,
                        ),
                      ),
                      const SizedBox(height: 12),
                      SlotPicker(
                        enrollmentId: session.enrollmentId,
                        timeZone: widget.timeZone,
                        selectedSlot: _rescheduleSlot,
                        refreshToken: _rescheduleSlotsToken,
                        onSelectSlot: (slot) {
                          if (_isRescheduling || _isCancelling) return;
                          setState(() => _rescheduleSlot = slot);
                        },
                      ),
                      const SizedBox(height: 12),
                      Wrap(
                        alignment: WrapAlignment.end,
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          TextButton(
                            onPressed: busy
                                ? null
                                : () => setState(() {
                                    _rescheduleOpen = false;
                                    _rescheduleSlot = null;
                                    _actionError = null;
                                  }),
                            child: const Text('Giữ lịch cũ'),
                          ),
                          FilledButton(
                            key: const ValueKey('confirm_reschedule_button'),
                            onPressed: (busy || _rescheduleSlot == null)
                                ? null
                                : () => _handleReschedule(session),
                            child: Text(
                              _isRescheduling
                                  ? 'Đang đổi…'
                                  : 'Xác nhận đổi lịch',
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
            ],
            const SizedBox(height: 12),
            if (!_confirmCancel)
              OutlinedButton.icon(
                key: const ValueKey('open_cancel_button'),
                style: OutlinedButton.styleFrom(
                  foregroundColor: theme.colorScheme.error,
                  side: BorderSide(color: theme.colorScheme.error),
                ),
                onPressed: busy
                    ? null
                    : () => setState(() {
                        _confirmCancel = true;
                        _rescheduleOpen = false;
                        _rescheduleSlot = null;
                        _actionError = null;
                      }),
                icon: const Icon(Icons.cancel_outlined),
                label: const Text('Hủy lịch buổi học này'),
              )
            else
              Container(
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
                        'Xác nhận hủy buổi học',
                        style: theme.textTheme.titleMedium?.copyWith(
                          color: theme.colorScheme.onErrorContainer,
                        ),
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      preview.willConsume
                          ? 'Hủy muộn (dưới 12 tiếng): Bạn vẫn sẽ bị tính trừ 1 buổi học.'
                          : 'Hủy đúng hạn (trên 12 tiếng): Bạn sẽ được hoàn lại 1 buổi vào gói.',
                      style: theme.textTheme.bodySmall?.copyWith(
                        color: theme.colorScheme.onErrorContainer,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    const SizedBox(height: 12),
                    TextField(
                      key: const ValueKey('cancel_reason_input'),
                      controller: _cancelReasonController,
                      enabled: !_isCancelling,
                      maxLines: 2,
                      maxLength: SessionDetailSheet.maxCancelReasonLength,
                      decoration: InputDecoration(
                        labelText: 'Lý do hủy (không bắt buộc)',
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
                          onPressed: busy
                              ? null
                              : () => setState(() {
                                  _confirmCancel = false;
                                  _actionError = null;
                                }),
                          child: const Text('Giữ lại buổi học'),
                        ),
                        FilledButton(
                          key: const ValueKey('confirm_cancel_button'),
                          style: FilledButton.styleFrom(
                            backgroundColor: theme.colorScheme.error,
                            foregroundColor: theme.colorScheme.onError,
                          ),
                          onPressed: busy ? null : () => _handleCancel(session),
                          child: Text(
                            _isCancelling ? 'Đang hủy…' : 'Xác nhận hủy',
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
          ],
        );
      },
    );
  }

  Widget _buildPreviewError(
    BuildContext context,
    String sessionId,
    Object error,
  ) {
    final theme = Theme.of(context);
    return Container(
      key: const ValueKey('cancel_preview_error'),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: theme.colorScheme.errorContainer,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: theme.colorScheme.error),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Semantics(
            container: true,
            liveRegion: true,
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
                    apiErrorMessage(error),
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.onErrorContainer,
                    ),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 8),
          OutlinedButton.icon(
            key: const ValueKey('cancel_preview_retry'),
            onPressed: () => ref.invalidate(cancelPreviewProvider(sessionId)),
            icon: const Icon(Icons.refresh),
            label: const Text('Thử lại'),
          ),
        ],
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
