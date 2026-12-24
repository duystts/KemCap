import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../../core/utils/date_time_utils.dart';
import '../../models/scheduling_models.dart';
import '../../providers/student_home_provider.dart';
import '../../providers/student_schedule_provider.dart';

class SlotPicker extends ConsumerStatefulWidget {
  const SlotPicker({
    required this.enrollmentId,
    required this.timeZone,
    required this.selectedSlot,
    required this.onSelectSlot,
    this.refreshToken = 0,
    super.key,
  });

  static const int horizonDays = 30;

  final String enrollmentId;
  final String timeZone;
  final SlotDto? selectedSlot;
  final ValueChanged<SlotDto> onSelectSlot;
  final int refreshToken;

  @override
  ConsumerState<SlotPicker> createState() => _SlotPickerState();
}

class _SlotPickerState extends ConsumerState<SlotPicker> {
  String? _selectedDate;

  static ({String weekday, String dayAndMonth, String semanticsDate}) _labels(
    String dateString,
    bool isToday,
  ) {
    final parts = dateString.split('-');
    final year = int.parse(parts[0]);
    final month = int.parse(parts[1]);
    final day = int.parse(parts[2]);
    final date = DateTime.utc(year, month, day);
    const shortWeekdays = {
      DateTime.monday: 'T2',
      DateTime.tuesday: 'T3',
      DateTime.wednesday: 'T4',
      DateTime.thursday: 'T5',
      DateTime.friday: 'T6',
      DateTime.saturday: 'T7',
      DateTime.sunday: 'CN',
    };
    const fullWeekdays = {
      DateTime.monday: 'Thứ 2',
      DateTime.tuesday: 'Thứ 3',
      DateTime.wednesday: 'Thứ 4',
      DateTime.thursday: 'Thứ 5',
      DateTime.friday: 'Thứ 6',
      DateTime.saturday: 'Thứ 7',
      DateTime.sunday: 'Chủ nhật',
    };
    final dayStr = day.toString().padLeft(2, '0');
    final monthStr = month.toString().padLeft(2, '0');
    return (
      weekday: isToday ? 'Hôm nay' : shortWeekdays[date.weekday]!,
      dayAndMonth: '$dayStr/$monthStr',
      semanticsDate: isToday
          ? 'Hôm nay ngày $dayStr/$monthStr'
          : '${fullWeekdays[date.weekday]} ngày $dayStr/$monthStr',
    );
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final now = ref.watch(schedulingClockProvider)();
    final today = DateTimeUtils.todayDateString(
      now: now,
      timeZone: widget.timeZone,
    );

    // Bao gồm cả ngày +30 để khớp giới hạn booking-horizon-days = 30 trên backend.
    final dates = [
      for (var i = 0; i <= SlotPicker.horizonDays; i++)
        DateTimeUtils.addDays(today, i),
    ];

    final effectiveDate =
        (_selectedDate != null && dates.contains(_selectedDate))
        ? _selectedDate!
        : dates.first;

    final SlotQuery query = (
      enrollmentId: widget.enrollmentId,
      dateString: effectiveDate,
      timeZone: widget.timeZone,
      refreshToken: widget.refreshToken,
    );
    final slotsAsync = ref.watch(availableSlotsProvider(query));

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 4,
          alignment: WrapAlignment.spaceBetween,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            Text(
              'Chọn ngày học (${SlotPicker.horizonDays} ngày tới)',
              style: theme.textTheme.titleSmall?.copyWith(
                fontWeight: FontWeight.w600,
              ),
            ),
            Text(
              'Múi giờ: ${DateTimeUtils.utcOffsetLabel(widget.timeZone)}',
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
          ],
        ),
        const SizedBox(height: 8),
        SingleChildScrollView(
          key: const ValueKey('slot_day_strip'),
          scrollDirection: Axis.horizontal,
          child: Row(
            children: [
              for (var index = 0; index < dates.length; index++) ...[
                if (index > 0) const SizedBox(width: 8),
                _DayChip(
                  dateString: dates[index],
                  labels: _labels(dates[index], index == 0),
                  isSelected: dates[index] == effectiveDate,
                  onTap: () => setState(() => _selectedDate = dates[index]),
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: 16),
        Text(
          'Chọn khung giờ rảnh phù hợp',
          style: theme.textTheme.titleSmall?.copyWith(
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 8),
        slotsAsync.when(
          loading: () => Semantics(
            container: true,
            liveRegion: true,
            child: Container(
              width: double.infinity,
              padding: const EdgeInsets.all(24),
              decoration: BoxDecoration(
                color: theme.colorScheme.surfaceContainerLowest,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: theme.colorScheme.outlineVariant),
              ),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const CircularProgressIndicator(),
                  const SizedBox(height: 12),
                  Text(
                    'Đang tìm các khung giờ trống của giáo viên…',
                    textAlign: TextAlign.center,
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
          ),
          error: (error, _) => Container(
            width: double.infinity,
            padding: const EdgeInsets.all(16),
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
                  key: const ValueKey('slot_picker_retry'),
                  onPressed: () =>
                      ref.invalidate(availableSlotsProvider(query)),
                  icon: const Icon(Icons.refresh),
                  label: const Text('Thử lại'),
                ),
              ],
            ),
          ),
          data: (slots) {
            if (slots.isEmpty) {
              return Container(
                width: double.infinity,
                padding: const EdgeInsets.all(20),
                decoration: BoxDecoration(
                  color: theme.colorScheme.surfaceContainerLowest,
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: theme.colorScheme.outlineVariant),
                ),
                child: Column(
                  children: [
                    Text(
                      'Không có khung giờ rảnh nào trong ngày này.',
                      textAlign: TextAlign.center,
                      style: theme.textTheme.bodyMedium?.copyWith(
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      'Giáo viên có thể đã kín lịch hoặc đã đăng ký ngày nghỉ. Vui lòng chọn ngày khác.',
                      textAlign: TextAlign.center,
                      style: theme.textTheme.bodySmall?.copyWith(
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              );
            }

            return Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final slot in slots)
                  _SlotTile(
                    slot: slot,
                    timeZone: widget.timeZone,
                    selected:
                        widget.selectedSlot?.startsAt == slot.startsAt &&
                        widget.selectedSlot?.endsAt == slot.endsAt,
                    onTap: () => widget.onSelectSlot(slot),
                  ),
              ],
            );
          },
        ),
      ],
    );
  }
}

class _DayChip extends StatelessWidget {
  const _DayChip({
    required this.dateString,
    required this.labels,
    required this.isSelected,
    required this.onTap,
  });

  final String dateString;
  final ({String weekday, String dayAndMonth, String semanticsDate}) labels;
  final bool isSelected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Semantics(
      button: true,
      selected: isSelected,
      label: labels.semanticsDate,
      child: Material(
        color: isSelected
            ? theme.colorScheme.primary
            : theme.colorScheme.surface,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(12),
          side: BorderSide(
            color: isSelected
                ? theme.colorScheme.primary
                : theme.colorScheme.outline,
            width: isSelected ? 2 : 1,
          ),
        ),
        child: InkWell(
          key: ValueKey('slot_day_$dateString'),
          borderRadius: BorderRadius.circular(12),
          onTap: onTap,
          child: ExcludeSemantics(
            child: ConstrainedBox(
              constraints: const BoxConstraints(minWidth: 72, minHeight: 64),
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 8,
                ),
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Text(
                      labels.weekday,
                      maxLines: 1,
                      style: theme.textTheme.labelSmall?.copyWith(
                        color: isSelected
                            ? theme.colorScheme.onPrimary
                            : theme.colorScheme.onSurfaceVariant,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      labels.dayAndMonth,
                      maxLines: 1,
                      style: theme.textTheme.titleSmall?.copyWith(
                        color: isSelected
                            ? theme.colorScheme.onPrimary
                            : theme.colorScheme.onSurface,
                        fontWeight: FontWeight.w700,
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

class _SlotTile extends StatelessWidget {
  const _SlotTile({
    required this.slot,
    required this.timeZone,
    required this.selected,
    required this.onTap,
  });

  final SlotDto slot;
  final String timeZone;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final startLabel = DateTimeUtils.formatTime(
      slot.startsAt,
      timeZone: timeZone,
    );
    final endLabel = DateTimeUtils.formatTime(slot.endsAt, timeZone: timeZone);
    final durationLabel = '${slot.durationMinutes} phút';
    final isoKey = slot.startsAt.toUtc().toIso8601String();

    return Semantics(
      button: true,
      selected: selected,
      label: 'Khung giờ $startLabel đến $endLabel, $durationLabel',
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
          key: ValueKey('slot_item_$isoKey'),
          borderRadius: BorderRadius.circular(12),
          onTap: onTap,
          child: ExcludeSemantics(
            child: ConstrainedBox(
              constraints: const BoxConstraints(minWidth: 124, minHeight: 52),
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 8,
                ),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        if (selected) ...[
                          Icon(
                            Icons.check,
                            size: 16,
                            color: theme.colorScheme.onPrimaryContainer,
                          ),
                          const SizedBox(width: 4),
                        ],
                        Flexible(
                          child: Text(
                            '$startLabel - $endLabel',
                            style: theme.textTheme.bodyMedium?.copyWith(
                              fontWeight: FontWeight.w600,
                              color: selected
                                  ? theme.colorScheme.onPrimaryContainer
                                  : theme.colorScheme.onSurface,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 2),
                    Text(
                      durationLabel,
                      style: theme.textTheme.labelSmall?.copyWith(
                        color: selected
                            ? theme.colorScheme.onPrimaryContainer
                            : theme.colorScheme.onSurfaceVariant,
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
