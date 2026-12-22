import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../../core/utils/date_time_utils.dart';
import '../../models/scheduling_models.dart';

class SessionFeedbackCard extends StatefulWidget {
  const SessionFeedbackCard({
    required this.session,
    required this.timeZone,
    required this.onSubmit,
    this.existingFeedback,
    super.key,
  });

  static const int maxCommentLength = 2000;

  final SessionDto session;
  final String timeZone;
  final Future<void> Function(int stars, String? comment) onSubmit;
  final SessionFeedbackDto? existingFeedback;

  @override
  State<SessionFeedbackCard> createState() => _SessionFeedbackCardState();
}

class _SessionFeedbackCardState extends State<SessionFeedbackCard> {
  final TextEditingController _commentController = TextEditingController();
  int _stars = 0;
  bool _submitting = false;
  bool _closed = false;

  @override
  void dispose() {
    _commentController.dispose();
    super.dispose();
  }

  Future<void> _handleSubmit() async {
    if (_stars == 0 || _submitting) return;
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = Scaffold.maybeOf(context);
    final trimmed = _commentController.text.trim();
    setState(() => _submitting = true);
    try {
      await widget.onSubmit(_stars, trimmed.isEmpty ? null : trimmed);
      if (messenger != null &&
          messenger.mounted &&
          scaffold != null &&
          scaffold.mounted) {
        messenger.showSnackBar(
          const SnackBar(content: Text('Cảm ơn bạn đã đánh giá buổi học!')),
        );
      }
    } catch (error) {
      if (messenger != null &&
          messenger.mounted &&
          scaffold != null &&
          scaffold.mounted) {
        messenger.showSnackBar(SnackBar(content: Text(apiErrorMessage(error))));
      }
      if (mounted &&
          error is ApiError &&
          error.code == 'FEEDBACK_WINDOW_CLOSED') {
        setState(() => _closed = true);
      }
    } finally {
      if (mounted) {
        setState(() => _submitting = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final existing = widget.existingFeedback;
    if (existing != null) {
      return Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Đánh giá của bạn', style: theme.textTheme.titleMedium),
              const SizedBox(height: 6),
              // STU-002: số sao ghi bằng chữ, không dùng ký tự sao trang trí.
              Text(
                'Mức chấm: ${existing.stars}/5 sao',
                style: theme.textTheme.bodyMedium?.copyWith(
                  fontWeight: FontWeight.w600,
                ),
              ),
              if (existing.comment != null && existing.comment!.isNotEmpty) ...[
                const SizedBox(height: 4),
                Text(existing.comment!, style: theme.textTheme.bodyMedium),
              ],
              const SizedBox(height: 6),
              Text(
                'Gửi ${DateTimeUtils.formatDateTime(existing.createdAt, timeZone: widget.timeZone)}. Chỉ bạn và giáo vụ xem được.',
                style: theme.textTheme.bodySmall?.copyWith(
                  color: theme.colorScheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ),
      );
    }

    if (_closed) return const SizedBox.shrink();

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Đánh giá buổi học', style: theme.textTheme.titleMedium),
            const SizedBox(height: 4),
            Text(
              'Buổi ${DateTimeUtils.formatDateTime(widget.session.startsAt, timeZone: widget.timeZone)}. Không bắt buộc, chỉ giáo vụ xem được.',
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
            const SizedBox(height: 12),
            Semantics(
              label: 'Số sao',
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  for (var n = 1; n <= 5; n++)
                    IconButton(
                      key: ValueKey('feedback_star_${widget.session.id}_$n'),
                      tooltip: '$n sao',
                      onPressed: _submitting
                          ? null
                          : () => setState(() => _stars = n),
                      icon: Semantics(
                        label: '$n sao',
                        selected: _stars == n,
                        child: Icon(
                          n <= _stars
                              ? Icons.star_rounded
                              : Icons.star_outline_rounded,
                          color: n <= _stars
                              ? theme.colorScheme.primary
                              : theme.colorScheme.outlineVariant,
                        ),
                      ),
                    ),
                ],
              ),
            ),
            const SizedBox(height: 8),
            TextField(
              key: ValueKey('feedback_comment_${widget.session.id}'),
              controller: _commentController,
              enabled: !_submitting,
              maxLines: 2,
              maxLength: SessionFeedbackCard.maxCommentLength,
              decoration: const InputDecoration(
                labelText: 'Nhận xét (không bắt buộc)',
                border: OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 8),
            Align(
              alignment: Alignment.centerRight,
              child: FilledButton(
                key: ValueKey('feedback_submit_${widget.session.id}'),
                onPressed: (_stars == 0 || _submitting) ? null : _handleSubmit,
                child: Text(_submitting ? 'Đang gửi…' : 'Gửi đánh giá'),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
