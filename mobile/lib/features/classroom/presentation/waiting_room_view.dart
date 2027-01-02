import 'dart:async';
import 'package:material_ui/material_ui.dart';
import '../../../core/utils/date_time_utils.dart';
import '../utils/countdown.dart';

/// Phòng chờ khi vào phòng học sớm hơn giờ mở (port `WaitingRoom.tsx`, CRS-002).
class WaitingRoomView extends StatefulWidget {
  const WaitingRoomView({
    required this.startsAt,
    required this.timeZone,
    required this.onOpen,
    required this.onBack,
    required this.onGoToSchedule,
    this.nowProvider,
    super.key,
  });

  final DateTime startsAt;
  final String timeZone;
  final VoidCallback onOpen;
  final VoidCallback onBack;
  final VoidCallback onGoToSchedule;
  final DateTime Function()? nowProvider;

  @override
  State<WaitingRoomView> createState() => _WaitingRoomViewState();
}

class _WaitingRoomViewState extends State<WaitingRoomView> {
  Timer? _countdownTimer;
  Timer? _retryTimer;
  late DateTime _now;
  bool _hasTriggeredOpen = false;

  DateTime _currentNow() => (widget.nowProvider?.call() ?? DateTime.now()).toUtc();

  DateTime get _opensAt => roomOpensAt(widget.startsAt);

  @override
  void initState() {
    super.initState();
    _now = _currentNow();
    _syncTimers();
  }

  @override
  void didUpdateWidget(covariant WaitingRoomView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.startsAt != widget.startsAt) {
      _cancelTimers();
      _hasTriggeredOpen = false;
      _now = _currentNow();
      _syncTimers();
    }
  }

  void _syncTimers() {
    final remaining = _opensAt.difference(_now);
    if (remaining <= Duration.zero) {
      _countdownTimer?.cancel();
      _countdownTimer = null;
      _startOpenRetryLoop();
      return;
    }

    _retryTimer?.cancel();
    _retryTimer = null;
    _countdownTimer ??= Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      final nextNow = _currentNow();
      setState(() {
        _now = nextNow;
      });
      if (_opensAt.difference(nextNow) <= Duration.zero) {
        _countdownTimer?.cancel();
        _countdownTimer = null;
        _startOpenRetryLoop();
      }
    });
  }

  void _startOpenRetryLoop() {
    if (!_hasTriggeredOpen) {
      _hasTriggeredOpen = true;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) widget.onOpen();
      });
    }
    _retryTimer ??= Timer.periodic(kWaitingRoomRetryInterval, (_) {
      if (mounted) widget.onOpen();
    });
  }

  void _cancelTimers() {
    _countdownTimer?.cancel();
    _countdownTimer = null;
    _retryTimer?.cancel();
    _retryTimer = null;
  }

  @override
  void dispose() {
    _cancelTimers();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final remaining = _opensAt.difference(_now);
    final isOpen = remaining <= Duration.zero;
    final countdownText = formatCountdown(remaining);
    final formattedStart = DateTimeUtils.formatDateTime(
      widget.startsAt,
      timeZone: widget.timeZone,
    );

    return Scaffold(
      appBar: AppBar(
        title: const Text('Phòng chờ'),
        leading: IconButton(
          tooltip: 'Quay lại',
          icon: const Icon(Icons.arrow_back),
          onPressed: widget.onBack,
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
                  Icons.hourglass_top_rounded,
                  size: 56,
                  color: theme.colorScheme.primary,
                ),
                const SizedBox(height: 16),
                Text(
                  'Phòng chờ',
                  style: theme.textTheme.headlineSmall?.copyWith(
                    fontWeight: FontWeight.w600,
                  ),
                ),
                const SizedBox(height: 12),
                Text(
                  'Buổi học bắt đầu lúc $formattedStart. '
                  'Phòng học sẽ mở trước giờ học 10 phút.',
                  textAlign: TextAlign.center,
                  style: theme.textTheme.bodyMedium?.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 24),
                Text(
                  isOpen
                      ? 'Phòng sắp mở, đang kết nối…'
                      : 'Thời gian còn lại:',
                  style: theme.textTheme.bodyMedium,
                ),
                if (!isOpen) ...[
                  const SizedBox(height: 8),
                  Text(
                    countdownText,
                    key: const ValueKey('waiting_room_countdown'),
                    style: theme.textTheme.headlineMedium?.copyWith(
                      fontWeight: FontWeight.w700,
                      fontFeatures: const [FontFeature.tabularFigures()],
                    ),
                  ),
                ],
                const SizedBox(height: 16),
                Text(
                  'Cứ để màn hình này mở, tới giờ hệ thống tự đưa bạn vào phòng.',
                  textAlign: TextAlign.center,
                  style: theme.textTheme.bodySmall?.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 24),
                OutlinedButton.icon(
                  onPressed: widget.onGoToSchedule,
                  icon: const Icon(Icons.arrow_back),
                  label: const Text('Quay lại lịch học'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
