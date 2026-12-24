import 'dart:async';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../core/network/api_error.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../../core/widgets/status_badge.dart';
import '../../auth/providers/auth_provider.dart';
import '../models/scheduling_models.dart';
import '../providers/student_home_provider.dart';
import '../providers/student_schedule_provider.dart';
import 'widgets/session_detail_sheet.dart';
import 'widgets/slot_picker.dart';

class StudentScheduleTab extends ConsumerStatefulWidget {
  const StudentScheduleTab({
    this.onJoinTap,
    this.initialTabIndex = 0,
    super.key,
  });

  final ValueChanged<SessionDto>? onJoinTap;
  final int initialTabIndex;

  @override
  ConsumerState<StudentScheduleTab> createState() => _StudentScheduleTabState();
}

class _StudentScheduleTabState extends ConsumerState<StudentScheduleTab> {
  final GlobalKey<ScaffoldState> _scaffoldKey = GlobalKey<ScaffoldState>();
  late int _activeSection;
  bool _showHistory = false;
  String? _selectedEnrollmentId;
  SlotDto? _selectedSlot;
  String? _selectedSlotEnrollmentId;
  int _bookingSlotsToken = 0;
  bool _isBooking = false;
  int _authEpoch = 0;

  @override
  void initState() {
    super.initState();
    _activeSection = widget.initialTabIndex == 1 ? 1 : 0;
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
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = _scaffoldKey.currentState;
    final authEpoch = _authEpoch;
    final outcome = await showModalBottomSheet<SessionSheetOutcome>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => SessionDetailSheet(
        initialSession: session,
        timeZone: timeZone,
        onJoinTap: widget.onJoinTap,
      ),
    );
    if (outcome != null && authEpoch == _authEpoch) {
      final message = outcome == SessionSheetOutcome.cancelled
          ? 'Đã hủy buổi học thành công!'
          : 'Đã đổi lịch buổi học!';
      _showSnackBar(messenger, scaffold, message);
    }
  }

  Future<void> _handleLoadMore() async {
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = _scaffoldKey.currentState;
    final authEpoch = _authEpoch;
    try {
      await ref.read(studentScheduleProvider.notifier).loadMoreSessions();
    } catch (error) {
      if (authEpoch == _authEpoch) {
        _showSnackBar(messenger, scaffold, apiErrorMessage(error));
      }
    }
  }

  Future<void> _handleBook(EnrollmentDto enrollment, SlotDto slot) async {
    if (_isBooking) return;
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = _scaffoldKey.currentState;
    final authEpoch = _authEpoch;
    final submittedEnrollmentId = enrollment.id;
    setState(() => _isBooking = true);
    try {
      await ref
          .read(studentScheduleProvider.notifier)
          .bookSession(
            enrollmentId: submittedEnrollmentId,
            startsAt: slot.startsAt,
          );
      if (authEpoch != _authEpoch) return;
      if (mounted) {
        setState(() {
          if (_selectedSlot == slot) {
            _selectedSlot = null;
            _selectedSlotEnrollmentId = null;
          }
          _bookingSlotsToken++;
          _activeSection = 0;
          _showHistory = false;
        });
      }
      _showSnackBar(messenger, scaffold, 'Đặt lịch học thành công!');
    } on ApiError catch (error) {
      if (authEpoch != _authEpoch) return;
      if (mounted) {
        if (error.code == 'SLOT_TAKEN') {
          setState(() {
            if (_selectedSlot == slot) {
              _selectedSlot = null;
              _selectedSlotEnrollmentId = null;
            }
            _bookingSlotsToken++;
          });
        } else if (error.code == 'NO_SESSIONS_LEFT' ||
            error.code == 'ENROLLMENT_NOT_ACTIVE') {
          setState(() {
            if (_selectedSlot == slot) {
              _selectedSlot = null;
              _selectedSlotEnrollmentId = null;
            }
          });
          unawaited(ref.read(studentScheduleProvider.notifier).refresh());
        }
      }
      _showSnackBar(messenger, scaffold, apiErrorMessage(error));
    } catch (error) {
      if (authEpoch != _authEpoch) return;
      _showSnackBar(messenger, scaffold, apiErrorMessage(error));
    } finally {
      if (mounted && authEpoch == _authEpoch) {
        setState(() => _isBooking = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    // Xóa toàn bộ state cục bộ khi đổi tài khoản hoặc đăng xuất để không rò slot/gói sang user mới.
    ref.listen<String?>(authProvider.select((s) => s.user?.id), (prev, next) {
      if (prev != next) {
        _authEpoch++;
        if (mounted) {
          setState(() {
            _selectedEnrollmentId = null;
            _selectedSlot = null;
            _selectedSlotEnrollmentId = null;
            _bookingSlotsToken = 0;
            _showHistory = false;
            _isBooking = false;
          });
        }
      }
    });

    final timeZone =
        ref.watch(authProvider.select((s) => s.user?.timezone)) ??
        DateTimeUtils.defaultTimeZone;
    final scheduleAsync = ref.watch(studentScheduleProvider);
    final now = ref.watch(schedulingClockProvider)().toUtc();

    return Scaffold(
      key: _scaffoldKey,
      appBar: AppBar(title: const Text('Lịch học')),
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
        error: (error, _) => _ScheduleErrorState(
          message: apiErrorMessage(error),
          onRetry: () => ref.read(studentScheduleProvider.notifier).retry(),
        ),
        data: (data) => Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
              child: Align(
                alignment: Alignment.centerLeft,
                child: Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    ChoiceChip(
                      key: const ValueKey('schedule_segment_sessions'),
                      avatar: const Icon(
                        Icons.calendar_today_outlined,
                        size: 18,
                      ),
                      label: const Text('Lịch của tôi'),
                      selected: _activeSection == 0,
                      onSelected: _isBooking
                          ? null
                          : (_) => setState(() => _activeSection = 0),
                    ),
                    ChoiceChip(
                      key: const ValueKey('schedule_segment_book'),
                      avatar: const Icon(Icons.add_circle_outline, size: 18),
                      label: const Text('Đặt lịch'),
                      selected: _activeSection == 1,
                      onSelected: _isBooking
                          ? null
                          : (_) => setState(() => _activeSection = 1),
                    ),
                  ],
                ),
              ),
            ),
            Expanded(
              child: _activeSection == 0
                  ? _buildMySessionsSection(context, data, timeZone, now)
                  : _buildBookingSection(context, data, timeZone),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildMySessionsSection(
    BuildContext context,
    StudentScheduleData data,
    String timeZone,
    DateTime nowUtc,
  ) {
    final theme = Theme.of(context);
    final items = _showHistory ? data.historySessions : data.upcomingSessions;

    return RefreshIndicator(
      onRefresh: () {
        setState(() => _bookingSlotsToken++);
        return ref.read(studentScheduleProvider.notifier).refresh();
      },
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(16),
        children: [
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              ChoiceChip(
                key: const ValueKey('filter_upcoming'),
                label: Text('Sắp tới (${data.upcomingSessions.length})'),
                selected: !_showHistory,
                onSelected: (_) => setState(() => _showHistory = false),
              ),
              ChoiceChip(
                key: const ValueKey('filter_history'),
                label: Text('Lịch sử (${data.historySessions.length})'),
                selected: _showHistory,
                onSelected: (_) => setState(() => _showHistory = true),
              ),
            ],
          ),
          const SizedBox(height: 12),
          if (items.isEmpty)
            Card(
              child: Padding(
                padding: const EdgeInsets.all(20),
                child: Column(
                  children: [
                    Text(
                      _showHistory
                          ? 'Chưa có lịch sử buổi học.'
                          : 'Bạn chưa có buổi học sắp tới.',
                      textAlign: TextAlign.center,
                      style: theme.textTheme.bodyMedium?.copyWith(
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                    if (!_showHistory) ...[
                      const SizedBox(height: 12),
                      FilledButton.icon(
                        key: const ValueKey('empty_upcoming_book_cta'),
                        onPressed: () => setState(() => _activeSection = 1),
                        icon: const Icon(Icons.add),
                        label: const Text('Đặt lịch ngay'),
                      ),
                    ],
                  ],
                ),
              ),
            )
          else
            for (final session in items) ...[
              _SessionCard(
                session: session,
                timeZone: timeZone,
                existingFeedback: data.submittedFeedbackBySessionId[session.id],
                canRate: session.canRate(nowUtc),
                onTap: () => _openSessionDetail(session, timeZone),
              ),
              const SizedBox(height: 8),
            ],
          if (_showHistory && data.hasMoreSessions) ...[
            const SizedBox(height: 8),
            OutlinedButton.icon(
              key: const ValueKey('load_more_sessions_button'),
              onPressed: data.isLoadingMore ? null : _handleLoadMore,
              icon: data.isLoadingMore
                  ? const SizedBox(
                      width: 16,
                      height: 16,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.expand_more),
              label: Text(
                data.isLoadingMore ? 'Đang tải thêm…' : 'Tải thêm lịch sử',
              ),
            ),
          ],
        ],
      ),
    );
  }

  Widget _buildBookingSection(
    BuildContext context,
    StudentScheduleData data,
    String timeZone,
  ) {
    final theme = Theme.of(context);
    final activeEnrollments = data.activeEnrollments;

    return RefreshIndicator(
      onRefresh: () {
        setState(() => _bookingSlotsToken++);
        return ref.read(studentScheduleProvider.notifier).refresh();
      },
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(16),
        children: [
          if (activeEnrollments.isEmpty)
            Card(
              key: const ValueKey('no_active_enrollment_card'),
              child: Padding(
                padding: const EdgeInsets.all(20),
                child: Column(
                  children: [
                    Text(
                      'Bạn chưa có gói học nào khả dụng',
                      textAlign: TextAlign.center,
                      style: theme.textTheme.titleMedium,
                    ),
                    const SizedBox(height: 8),
                    Text(
                      'Để đặt lịch học, bạn cần có ít nhất một gói học đang kích hoạt và còn buổi học. Vui lòng liên hệ giáo vụ để được hỗ trợ.',
                      textAlign: TextAlign.center,
                      style: theme.textTheme.bodyMedium?.copyWith(
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
            )
          else ...[
            Text(
              'Gói học áp dụng',
              style: theme.textTheme.titleSmall?.copyWith(
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(height: 8),
            ..._buildEnrollmentSelectors(
              context,
              activeEnrollments,
              timeZone,
            ),
            const SizedBox(height: 16),
            Builder(
              builder: (context) {
                final currentEnrollment = activeEnrollments.firstWhere(
                  (e) => e.id == _selectedEnrollmentId,
                  orElse: () => activeEnrollments.first,
                );
                final activeSelectedSlot =
                    _selectedSlotEnrollmentId == currentEnrollment.id
                    ? _selectedSlot
                    : null;
                return Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (currentEnrollment.sessionsRemaining <= 0) ...[
                      Container(
                        key: const ValueKey('zero_sessions_warning'),
                        padding: const EdgeInsets.all(12),
                        decoration: BoxDecoration(
                          color: theme.colorScheme.secondaryContainer,
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: Text(
                          'Gói này hiện không còn buổi khả dụng để đặt mới.',
                          style: theme.textTheme.bodyMedium?.copyWith(
                            color: theme.colorScheme.onSecondaryContainer,
                          ),
                        ),
                      ),
                      const SizedBox(height: 12),
                    ],
                    SlotPicker(
                      enrollmentId: currentEnrollment.id,
                      timeZone: timeZone,
                      selectedSlot: activeSelectedSlot,
                      refreshToken: _bookingSlotsToken,
                      onSelectSlot: (slot) {
                        if (_isBooking) return;
                        setState(() {
                          _selectedSlot = slot;
                          _selectedSlotEnrollmentId = currentEnrollment.id;
                        });
                      },
                    ),
                    if (activeSelectedSlot != null) ...[
                      const SizedBox(height: 16),
                      _BookingConfirmationBar(
                        slot: activeSelectedSlot,
                        timeZone: timeZone,
                        isBooking: _isBooking,
                        onClear: () => setState(() {
                          _selectedSlot = null;
                          _selectedSlotEnrollmentId = null;
                        }),
                        onConfirm: () =>
                            _handleBook(currentEnrollment, activeSelectedSlot),
                      ),
                    ],
                  ],
                );
              },
            ),
          ],
        ],
      ),
    );
  }

  List<Widget> _buildEnrollmentSelectors(
    BuildContext context,
    List<EnrollmentDto> enrollments,
    String timeZone,
  ) {
    final theme = Theme.of(context);
    final selectedId = enrollments.any((e) => e.id == _selectedEnrollmentId)
        ? _selectedEnrollmentId
        : enrollments.first.id;

    return [
      for (final enrollment in enrollments) ...[
        Semantics(
          container: true,
          button: true,
          selected: enrollment.id == selectedId,
          child: Material(
            color: enrollment.id == selectedId
                ? theme.colorScheme.primaryContainer
                : theme.colorScheme.surface,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(12),
              side: BorderSide(
                color: enrollment.id == selectedId
                    ? theme.colorScheme.primary
                    : theme.colorScheme.outline,
                width: enrollment.id == selectedId ? 2 : 1,
              ),
            ),
            child: InkWell(
              key: ValueKey('enrollment_card_${enrollment.id}'),
              borderRadius: BorderRadius.circular(12),
              onTap: _isBooking
                  ? null
                  : () {
                      if (enrollment.id == selectedId) return;
                      setState(() {
                        _selectedEnrollmentId = enrollment.id;
                        _selectedSlot = null;
                        _selectedSlotEnrollmentId = null;
                      });
                    },
              child: Padding(
                padding: const EdgeInsets.all(14),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Wrap(
                      spacing: 8,
                      runSpacing: 4,
                      alignment: WrapAlignment.spaceBetween,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            if (enrollment.id == selectedId) ...[
                              Icon(
                                Icons.check_circle,
                                size: 18,
                                color: theme.colorScheme.primary,
                              ),
                              const SizedBox(width: 6),
                            ],
                            Flexible(
                              child: Text(
                                'Gói ${enrollment.sessionMinutes} phút/buổi',
                                style: theme.textTheme.titleSmall?.copyWith(
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                          ],
                        ),
                        const StatusBadge(status: 'ACTIVE'),
                      ],
                    ),
                    const SizedBox(height: 6),
                    Text(
                      'Còn lại: ${enrollment.sessionsRemaining} / ${enrollment.sessionsTotal} buổi',
                      style: theme.textTheme.bodyMedium?.copyWith(
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      'Đã học: ${enrollment.sessionsConsumed} · Đã đặt: ${enrollment.sessionsReserved}',
                      style: theme.textTheme.bodySmall?.copyWith(
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                    if (enrollment.expiresAt != null) ...[
                      const SizedBox(height: 2),
                      Text(
                        'Hạn dùng: ${DateTimeUtils.formatDate(enrollment.expiresAt!, timeZone: timeZone)}',
                        style: theme.textTheme.bodySmall?.copyWith(
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
        const SizedBox(height: 8),
      ],
    ];
  }
}

class _SessionCard extends StatelessWidget {
  const _SessionCard({
    required this.session,
    required this.timeZone,
    required this.existingFeedback,
    required this.canRate,
    required this.onTap,
  });

  final SessionDto session;
  final String timeZone;
  final SessionFeedbackDto? existingFeedback;
  final bool canRate;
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
      child: InkWell(
        key: ValueKey('session_card_${session.id}'),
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
                  if (session.status == SessionStatus.completed &&
                      existingFeedback != null)
                    Text(
                      'Đã đánh giá ${existingFeedback!.stars}/5 sao',
                      style: theme.textTheme.labelSmall?.copyWith(
                        color: theme.colorScheme.primary,
                        fontWeight: FontWeight.w600,
                      ),
                    )
                  else if (session.status == SessionStatus.completed && canRate)
                    Text(
                      'Có thể đánh giá',
                      style: theme.textTheme.labelSmall?.copyWith(
                        color: theme.colorScheme.primary,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _BookingConfirmationBar extends StatelessWidget {
  const _BookingConfirmationBar({
    required this.slot,
    required this.timeZone,
    required this.isBooking,
    required this.onClear,
    required this.onConfirm,
  });

  final SlotDto slot;
  final String timeZone;
  final bool isBooking;
  final VoidCallback onClear;
  final VoidCallback onConfirm;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final dateLabel = DateTimeUtils.formatDate(
      slot.startsAt,
      timeZone: timeZone,
    );
    final startLabel = DateTimeUtils.formatTime(
      slot.startsAt,
      timeZone: timeZone,
    );
    final endLabel = DateTimeUtils.formatTime(slot.endsAt, timeZone: timeZone);

    return Card(
      key: const ValueKey('booking_confirmation_bar'),
      color: theme.colorScheme.primaryContainer,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              'Khung giờ đã chọn',
              style: theme.textTheme.labelMedium?.copyWith(
                color: theme.colorScheme.onPrimaryContainer,
              ),
            ),
            const SizedBox(height: 4),
            Text(
              '$dateLabel · $startLabel - $endLabel (${slot.durationMinutes} phút)',
              style: theme.textTheme.titleSmall?.copyWith(
                fontWeight: FontWeight.w700,
                color: theme.colorScheme.onPrimaryContainer,
              ),
            ),
            const SizedBox(height: 12),
            Wrap(
              alignment: WrapAlignment.end,
              spacing: 8,
              runSpacing: 8,
              children: [
                TextButton(
                  onPressed: isBooking ? null : onClear,
                  child: const Text('Hủy chọn'),
                ),
                FilledButton(
                  key: const ValueKey('confirm_booking_button'),
                  onPressed: isBooking ? null : onConfirm,
                  child: Text(
                    isBooking ? 'Đang đặt lịch…' : 'Xác nhận đặt buổi',
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _ScheduleErrorState extends StatelessWidget {
  const _ScheduleErrorState({required this.message, required this.onRetry});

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
              key: const ValueKey('schedule_retry_button'),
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
